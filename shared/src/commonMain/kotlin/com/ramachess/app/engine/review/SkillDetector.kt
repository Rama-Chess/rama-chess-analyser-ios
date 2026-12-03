package com.ramachess.app.engine.review

import com.ramachess.app.engine.ChessGame
import com.ramachess.app.engine.ChessMove
import com.ramachess.app.engine.MoveQuality
import com.ramachess.app.engine.PieceColor
import com.ramachess.app.engine.Square
import com.ramachess.app.engine.coach.Board
import com.ramachess.app.engine.coach.LineKind
import com.ramachess.app.engine.coach.LegalMove
import com.ramachess.app.engine.coach.Man
import com.ramachess.app.engine.coach.MoveFacts
import com.ramachess.app.engine.coach.other
import com.ramachess.app.engine.coach.value
import kotlin.math.abs
import jcompat.lang.Integer

/** One skill shown on one move. [moveIndex] = index into the game's moves (0 = White's first move). */
data class SkillHit(val moveIndex: Int, val skill: String)

/*
 * Finds the skills of the Skills page in a game, with real board logic (the coach's Board / MoveFacts on
 * top of the app's ChessGame) plus the review's grades: a tactic only counts when the move was not an
 * inaccuracy, mistake, blunder or missed win (a fork that loses the queen teaches nothing).
 * Pure Kotlin, no Android - unit tested (SkillDetectorTest).
 */
object SkillDetector {

    private val BAD = setOf(MoveQuality.INACCURACY, MoveQuality.MISTAKE, MoveQuality.BLUNDER, MoveQuality.MISSED_WIN)

    /** Skills of the side [white] in a graded game. */
    fun detect(report: GameReport, white: Boolean): List<SkillHit> =
        detect(report.game.fens, report.game.ucis, white, report.moves.map { it.quality }, report.game.book)

    /** Tests / no engine: a start FEN and the moves (UCI or SAN); every move counts as sound. */
    fun detectLine(startFen: String, moves: List<String>, white: Boolean, qualities: List<MoveQuality?>? = null): List<SkillHit> {
        val g = ChessGame().apply { loadFen(startFen) }
        val fens = arrayListOf(g.getFen()); val ucis = ArrayList<String>()
        for (mv in moves) {
            val b = Board.of(g.getFen()) ?: break
            val lm = b.find(mv) ?: error("illegal move $mv in ${g.getFen()}")
            g.makeMove(lm.from, lm.to, lm.promo)
            ucis.add(lm.from.algebraic + lm.to.algebraic + (lm.promo ?: ""))
            fens.add(g.getFen())
        }
        val q = qualities ?: List(ucis.size) { null }
        return detect(fens, ucis, white, q, q.map { it == MoveQuality.BOOK })
    }

    /** Sum of hits per skill (what one game adds to the tree). */
    fun gains(hits: List<SkillHit>): Map<String, Int> = hits.groupingBy { it.skill }.eachCount()

    fun detect(fens: List<String>, ucis: List<String>, white: Boolean, qualities: List<MoveQuality?>, book: List<Boolean>): List<SkillHit> {
        val n = minOf(ucis.size, fens.size - 1)
        if (n <= 0) return emptyList()
        // Every move as the rules engine records it (captured piece, castle, en passant), in one replay.
        val played = ArrayList<ChessMove?>(n)
        run {
            val g = ChessGame().apply { loadFen(fens[0]) }
            for (i in 0 until n) {
                val u = ucis[i]
                val f = Square.fromAlgebraic(u.take(2)); val t = Square.fromAlgebraic(u.drop(2).take(2))
                if (f == null || t == null || !g.makeMove(f, t, u.getOrNull(4))) { played.add(null); continue }
                played.add(g.moveHistory.lastOrNull())
            }
        }
        val boards = HashMap<Int, Board?>()
        fun board(i: Int): Board? = if (i < 0 || i >= fens.size) null else boards.getOrPut(i) { Board.of(fens[i]) }
        val phases = ReviewGrader.phases(fens.take(n + 1), book.take(n))
        val firstWhite = fens[0].split(" ").getOrNull(1) != "b"
        val out = ArrayList<SkillHit>()
        var bookSeen = 0
        val oneShot = HashSet<String>()   // skills that count once per game

        for (i in 0 until n) {
            val moverWhite = (i % 2 == 0) == firstWhite
            if (moverWhite != white) continue
            val q = qualities.getOrNull(i)
            val ok = q == null || q !in BAD
            fun hit(id: String) { out.add(SkillHit(i, id)) }
            fun once(id: String) { if (oneShot.add(id)) hit(id) }

            if (q == MoveQuality.BOOK) {
                bookSeen++
                if (bookSeen in 1..4) hit("book$bookSeen")
            }
            val bB = board(i) ?: continue
            val lm = bB.find(ucis[i]) ?: continue
            val f = runCatching { MoveFacts(bB, lm) }.getOrNull() ?: continue
            val bA = f.after
            val me = bB.turn; val opp = me.other()
            val prev = played.getOrNull(i - 1)
            val next = played.getOrNull(i + 1)
            val afterNext = if (i + 2 <= n) board(i + 2) else null
            val type = f.type
            val phase = phases.getOrElse(i) { GamePhase.MIDDLEGAME }
            val rec = played.getOrNull(i)

            // ── endgame types (once a game, when the player kept it clean) ──
            endgameType(bA)?.let { kind ->
                val mine = (i until n).filter { j -> ((j % 2 == 0) == firstWhite) == white && endgameType(board(j + 1) ?: return@filter false) == kind }
                val clean = mine.none { qualities.getOrNull(it) in setOf(MoveQuality.MISTAKE, MoveQuality.BLUNDER, MoveQuality.MISSED_WIN) }
                if (mine.size >= 3 && clean) once(kind)
            }

            if (!ok) continue

            // ── fundamentals ──
            if (lm.captured != null) hit("captures")
            if (f.check && !f.mate) hit("checks")
            if (f.castle) hit("castles")
            if (f.mate) hit("checkmates")
            val captureDefended = lm.captured != null && bB.attackers(lm.to, opp).isNotEmpty()
            if (lm.captured != null && rec?.isEnPassant != true && !captureDefended) hit("free_pieces")
            if (f.defended != null) hit("defends")
            if (isRetreat(bB, bA, lm, me)) hit("retreats")

            // ── openings ──
            if (phase == GamePhase.OPENING || i < 30) {
                if (f.developsPiece) hit("develops")
                if (type == 'p' && lm.to.file in 3..4 && lm.to.rank in 3..4) hit("pawns_center")
                if (strikesCentre(bA, lm, me)) hit("strikes_center")
                if (!rooksConnected(bB, me) && rooksConnected(bA, me)) once("connects_rooks")
                if (!developed(bB, me) && developed(bA, me)) once("completes_development")
                if (type == 'b' && isFianchetto(bA, lm.to, me)) hit("fianchetto")
            }

            // ── tactics ──
            val recapture = prev?.captured != null && prev.to == lm.to && lm.captured != null
            if (recapture) hit("recaptures")
            if (captureDefended && value(lm.captured) > value(type)) hit("winning_captures")
            if (blocks(bB, bA, lm, me)) hit("blocks")
            val fork = f.fork
            if (fork.size >= 2 && fork.count { it.type != 'p' } >= 2) {
                hit("forks")
                if (type == 'n') hit("knight_forks")
                if (fork.any { it.type == 'k' } && fork.any { it.type == 'q' }) hit("royal_forks")
            }
            f.newLine?.let { l ->
                when (l.kind) {
                    LineKind.PIN_ABSOLUTE -> { hit("pins"); hit("absolute_pins") }
                    LineKind.PIN_RELATIVE -> hit("pins")
                    LineKind.SKEWER -> hit("skewers")
                }
            }
            if (attacksPinned(bB, bA, lm, f, me)) hit("attacks_pinned")
            if (exploitsPin(bB, lm, me)) hit("exploits_pins")
            if (f.discoveredCheck != null) hit("discovered_checks")
            else if (f.discoveredAttack != null) hit("discovered_attacks")
            if (f.check) bA.king(opp)?.let { k -> if (bA.attackers(k, me).size >= 2) hit("double_checks") }
            if (removesDefender(bB, bA, lm, me)) hit("removes_defender")
            if (traps(bA, f, me)) hit("traps")
            if (counterThreat(bB, bA, prev, lm, f, me)) hit("counter_threats")
            threats(bB, bA, me)?.let { (mateDefended, tacticDefended) ->
                if (mateDefended) hit("defends_mate")
                if (tacticDefended) hit("defends_tactics")
            }
            if (q == MoveQuality.BRILLIANT) hit("brilliant_sacs")
            if (type == 'q' && f.leftHanging && !f.mate && (q == null || q in setOf(MoveQuality.BRILLIANT, MoveQuality.GREAT, MoveQuality.BEST, MoveQuality.EXCELLENT)) &&
                (lm.captured == null || value(lm.captured) < 9)) hit("queen_sacs")

            // ── strategy ──
            val equalTrade = (recapture && value(prev?.captured) == value(lm.captured) && value(lm.captured) >= 3) ||
                (lm.captured != null && value(lm.captured) >= 3 && value(lm.captured) == value(type) && next?.captured != null && next.to == lm.to)
            if (equalTrade) {
                hit("equal_trades")
                if (bB.material(me) - bB.material(opp) >= 2) hit("simplifies")
            }
            if (powerfulBishop(bB, bA, lm, me, phase)) hit("powerful_bishops")
            if (type == 'r' && !f.castle && lm.to.file != lm.from.file && openFile(bA, lm.to.file, me)) hit("rook_open_file")
            if (type == 'r' && doubledRooks(bA, me) && !doubledRooks(bB, me)) hit("doubles_rooks")
            if (battery(bA, lm.to, me) && !battery(bB, lm.from, me)) hit("batteries")
            if (preventsCastling(bB, afterNext, lm, f, next, opp)) hit("prevents_castling")
            val kicked = next != null && f.newTargets.any { tg -> tg.type in "nbrq" && next.from == tg.sq }
            if (type == 'p' && kicked) hit("kicks")
            if (type != 'p' && type != 'k' && next != null) {
                val was = bB.targetsOf(lm.from).map { it.sq }.toSet()
                val tempo = f.newTargets.any { tg -> tg.type != 'k' && tg.sq !in was && next.from == tg.sq &&
                    (value(tg.type) > value(type) || !bA.isDefended(tg)) }
                if (tempo) { hit("wins_tempo"); if (f.developsPiece) hit("develops_tempo") }
            }
            if (outpost(bA, lm.to, type, me)) hit("outposts")
            if (avoidsTrade(bB, bA, lm, me)) hit("avoids_trades")
            if (lm.captured != null) {
                val before = pawnWeakness(bB, opp)
                val after = maxOf(pawnWeakness(bA, opp), afterNext?.let { pawnWeakness(it, opp) } ?: 0)
                if (after > before) hit("damages_pawns")
            }
            if (rec?.isEnPassant == true) hit("en_passant")
            if (type == 'p' && pawnWeakness(bA, me) < pawnWeakness(bB, me)) hit("improves_pawns")
            if (pawnStorm(bA, lm, me, phase)) hit("pawn_storms")

            // ── endgames ──
            if (lm.promo != null) hit("promotions")
            if (f.mate) {
                if (f.mateKind == "backrank") hit("backrank_mates")
                if (ladderMate(bA, lm.to, me)) hit("ladder_mates")
                val oppBare = bA.men(opp).none { it.type in "nbrq" }
                if (oppBare && type == 'q') hit("queen_mates")
                if (oppBare && type == 'r') hit("rook_mates")
            }
            if (f.passer != null) hit("pushes_passer")
            if (lm.promo == null && newPasser(bB, bA, me)) hit("makes_passer")
            if (type == 'k' && !f.castle && (phase == GamePhase.ENDGAME || bB.isEndgame) && bA.kingCentrality(me) < bB.kingCentrality(me)) hit("activates_king")
            val seventh = if (me == PieceColor.WHITE) 6 else 1
            if (type == 'r' && lm.to.rank == seventh && lm.from.rank != seventh) {
                val last = if (me == PieceColor.WHITE) 7 else 0
                if (bA.men(opp).any { (it.type == 'p' && it.sq.rank == seventh) || (it.type == 'k' && it.sq.rank == last) }) hit("rook_seventh")
                if (bA.men(me).count { it.type == 'r' && it.sq.rank == seventh } >= 2) hit("rooks_seventh_connected")
            }
            if (type == 'r' && rookBehindPasser(bA, lm, me, own = true)) hit("rook_supports_passer")
            if (type == 'r' && rookBehindPasser(bA, lm, me, own = false)) hit("rook_blocks_passer")
            if (protectedPassers(bA, me) > protectedPassers(bB, me)) hit("protected_passer")
            if (f.takesOpposition && (bA.pawnEnding || bA.isEndgame)) hit("opposition")
        }
        return out
    }

    // ── helpers (all plain geometry on the coach's Board) ────────────────────────────────

    private val PieceColor.up get() = if (this == PieceColor.WHITE) 1 else -1

    /** "kp_endgame" / "queen_endgame" / "rook_endgame" / "minor_endgame" or null. */
    internal fun endgameType(b: Board): String? {
        val all = b.men(PieceColor.WHITE) + b.men(PieceColor.BLACK)
        val pieces = all.filter { it.type != 'k' && it.type != 'p' }
        val pawns = all.count { it.type == 'p' }
        val kinds = pieces.map { it.type }.toSet()
        fun each(t: Char) = b.count(PieceColor.WHITE, t) >= 1 && b.count(PieceColor.BLACK, t) >= 1
        return when {
            pieces.isEmpty() && pawns > 0 -> "kp_endgame"
            kinds == setOf('q') && each('q') -> "queen_endgame"
            kinds == setOf('r') && each('r') -> "rook_endgame"
            kinds.isNotEmpty() && kinds.all { it == 'n' || it == 'b' } && pieces.size <= 4 &&
                b.men(PieceColor.WHITE).any { it.type in "nb" } && b.men(PieceColor.BLACK).any { it.type in "nb" } -> "minor_endgame"
            else -> null
        }
    }

    private fun isRetreat(bB: Board, bA: Board, lm: LegalMove, me: PieceColor): Boolean {
        val t = lm.piece.type.lowercaseChar()
        if (t !in "nbrq" || lm.captured != null) return false
        if ((lm.to.rank - lm.from.rank) * me.up >= 0) return false
        val wasLoose = bB.hanging(me).any { it.sq == lm.from }
        return wasLoose && bA.hanging(me).none { it.sq == lm.to }
    }

    private fun strikesCentre(bA: Board, lm: LegalMove, me: PieceColor): Boolean {
        if (lm.piece.type.lowercaseChar() != 'p' || lm.from.file !in 2..5) return false
        if (lm.captured == 'p' && lm.to.file in 2..5 && lm.to.rank in 3..4) return true
        return bA.targetsOf(lm.to).any { it.type == 'p' && it.sq.file in 2..5 && it.sq.rank in 3..4 }
    }

    private fun homeRank(c: PieceColor) = if (c == PieceColor.WHITE) 0 else 7

    internal fun rooksConnected(b: Board, c: PieceColor): Boolean {
        val r = b.men(c).filter { it.type == 'r' && it.sq.rank == homeRank(c) }
        if (r.size != 2) return false
        val (a, z) = r[0].sq.file to r[1].sq.file
        return (minOf(a, z) + 1 until maxOf(a, z)).none { b.at(Square(it, homeRank(c))) != null }
    }

    /** Both knights and both bishops off their first squares, and the king castled (or at least off e1/e8 with the rooks connected). */
    internal fun developed(b: Board, c: PieceColor): Boolean {
        val h = homeRank(c)
        val minorsHome = listOf(1, 2, 5, 6).any { f -> b.at(Square(f, h))?.let { it.color == c && it.type.lowercaseChar() in "nb" } == true }
        if (minorsHome) return false
        val k = b.king(c) ?: return false
        return k.rank == h && (k.file == 6 || k.file == 2 || k.file == 1)
    }

    private fun isFianchetto(b: Board, to: Square, c: PieceColor): Boolean {
        val r = if (c == PieceColor.WHITE) 1 else 6
        if (to.rank != r || (to.file != 1 && to.file != 6)) return false
        val p = b.at(Square(to.file, to.rank + c.up))
        return p != null && p.color == c && p.type.lowercaseChar() == 'p'
    }

    private fun between(a: Square, z: Square): List<Square> {
        val df = Integer.signum(z.file - a.file); val dr = Integer.signum(z.rank - a.rank)
        if (!(a.file == z.file || a.rank == z.rank || abs(a.file - z.file) == abs(a.rank - z.rank))) return emptyList()
        val out = ArrayList<Square>()
        var s = Square(a.file + df, a.rank + dr)
        while (s != z && s.isValid()) { out.add(s); s = Square(s.file + df, s.rank + dr) }
        return out
    }

    /** The move stands between an enemy long-range piece and the king or a loose / bigger piece it was hitting. */
    private fun blocks(bB: Board, bA: Board, lm: LegalMove, me: PieceColor): Boolean {
        if (lm.piece.type.lowercaseChar() == 'k' || lm.captured != null) return false
        for (x in bB.men(me)) {
            if (x.sq == lm.from || (x.type != 'k' && value(x.type) < 3)) continue
            for (s in bB.attackers(x.sq, me.other())) {
                if (s.type !in "brq") continue
                val worth = x.type == 'k' || !bB.isDefended(x) || value(s.type) < value(x.type)
                if (worth && lm.to in between(s.sq, x.sq) && bA.attackers(x.sq, me.other()).none { it.sq == s.sq }) return true
            }
        }
        return false
    }

    private fun attacksPinned(bB: Board, bA: Board, lm: LegalMove, f: MoveFacts, me: PieceColor): Boolean {
        val pins = bA.lines(me).filter { it.kind != LineKind.SKEWER && it.attacker.sq != f.landed }
        if (pins.isEmpty()) return false
        val was = bB.targetsOf(lm.from).map { it.sq }.toSet()
        return f.newTargets.any { tg -> tg.sq !in was && pins.any { it.front.sq == tg.sq } }
    }

    /** Takes a piece whose only defenders are pinned by us. */
    private fun exploitsPin(bB: Board, lm: LegalMove, me: PieceColor): Boolean {
        if (lm.captured == null) return false
        val def = bB.attackers(lm.to, me.other())
        if (def.isEmpty()) return false
        val pins = bB.lines(me).filter { it.kind != LineKind.SKEWER }
        return def.all { d -> pins.any { p -> p.front.sq == d.sq && lm.to !in between(p.attacker.sq, p.back.sq) && lm.to != p.attacker.sq } }
    }

    /** Takes the only defender of another enemy piece we attack - that piece is loose now. */
    private fun removesDefender(bB: Board, bA: Board, lm: LegalMove, me: PieceColor): Boolean {
        if (lm.captured == null) return false
        val opp = me.other()
        val looseBefore = bB.hanging(opp).map { it.sq }.toSet()
        for (x in bB.men(opp)) {
            if (x.sq == lm.to || x.type == 'k' || value(x.type) < 3 || x.sq in looseBefore) continue
            if (bB.attackers(x.sq, me).isEmpty()) continue
            val defs = bB.attackers(x.sq, opp)
            if (defs.size == 1 && defs[0].sq == lm.to && bA.hanging(opp).any { it.sq == x.sq }) return true
        }
        return false
    }

    /** After the move an enemy piece (knight or more) is attacked by the moved piece and has no safe square. */
    private fun traps(bA: Board, f: MoveFacts, me: PieceColor): Boolean {
        val opp = me.other()
        for (tg in f.newTargets) {
            if (tg.type !in "nbrq") continue
            if (bA.hanging(opp).none { it.sq == tg.sq }) continue
            val exits = bA.game.getLegalMoves(tg.sq)
            val safe = exits.any { s -> squareSafe(bA, s, tg, me) }
            if (!safe) return true
        }
        return false
    }

    private fun squareSafe(b: Board, s: Square, m: Man, me: PieceColor): Boolean {
        val there = b.at(s)
        if (there != null && there.color == me && value(there.type) >= value(m.type)) return true   // trades itself off at least
        val atk = b.attackers(s, me).filter { it.sq != s }
        if (atk.isEmpty()) return true
        val defended = b.attackers(s, m.piece.color).any { it.sq != m.sq }
        return defended && atk.minOf { value(it.type) } >= value(m.type)
    }

    /** The opponent just hit one of our pieces; instead of saving it we make a threat at least as big. */
    private fun counterThreat(bB: Board, bA: Board, prev: ChessMove?, lm: LegalMove, f: MoveFacts, me: PieceColor): Boolean {
        prev ?: return false
        val hitNow = bB.hanging(me).filter { h -> value(h.type) >= 3 && bB.attackers(h.sq, me.other()).any { it.sq == prev.to } }
        if (hitNow.isEmpty()) return false
        if (hitNow.any { it.sq == lm.from } || lm.to == prev.to) return false
        if (bA.hanging(me).none { h -> hitNow.any { it.sq == h.sq } }) return false   // it defended after all
        val v = hitNow.maxOf { value(it.type) }
        return f.check || f.fork.size >= 2 || (f.winsNext != null && value(f.winsNext!!.type) >= v) || f.mateThreat != null
    }

    /**
     * What the opponent threatened before the move (a mate in one, or a fork of two pieces), and whether
     * the move took it away. Null when nothing was threatened.
     */
    private fun threats(bB: Board, bA: Board, me: PieceColor): Pair<Boolean, Boolean>? {
        val flipped = bB.flipped ?: return null
        val oppMoves = flipped.legal
        val mateBefore = oppMoves.any { it.isMate }
        val forkBefore = oppMoves.any { forksMe(flipped, it, me) }
        if (!mateBefore && !forkBefore) return null
        val after = bA.legal
        val mateAfter = after.any { it.isMate }
        val forkAfter = after.any { forksMe(bA, it, me) }
        return (mateBefore && !mateAfter) to (forkBefore && !forkAfter)
    }

    private fun forksMe(b: Board, m: LegalMove, me: PieceColor): Boolean {
        val t = m.piece.type.lowercaseChar()
        if (t == 'k') return false
        val after = Board.of(m.after)
        if (after.hanging(m.piece.color).any { it.sq == m.to }) return false   // the forking piece just drops
        val targets = after.forkTargets(m.to).filter { it.piece.color == me && it.type != 'p' }
        return targets.size >= 2
    }

    private fun powerfulBishop(bB: Board, bA: Board, lm: LegalMove, me: PieceColor, phase: GamePhase): Boolean {
        val opp = me.other()
        val pairNow = bA.count(me, 'b') >= 2 && bA.count(opp, 'b') < 2
        val pairBefore = bB.count(me, 'b') >= 2 && bB.count(opp, 'b') < 2
        if (pairNow && !pairBefore) return true
        if (lm.piece.type.lowercaseChar() != 'b' || phase == GamePhase.OPENING) return false
        return bA.attacksFrom(lm.to).size >= 9 && bA.hanging(me).none { it.sq == lm.to }
    }

    /** No pawns of the mover on the file (open or half-open). */
    private fun openFile(b: Board, file: Int, me: PieceColor): Boolean =
        b.men(me).none { it.type == 'p' && it.sq.file == file }

    internal fun doubledRooks(b: Board, c: PieceColor): Boolean {
        val r = b.men(c).filter { it.type == 'r' }
        for (i in r.indices) for (j in i + 1 until r.size) {
            if (r[i].sq.file == r[j].sq.file && between(r[i].sq, r[j].sq).none { b.at(it) != null }) return true
        }
        return false
    }

    /** A queen lined up with a bishop (diagonal) or a rook (file / rank) behind or in front of the piece on [sq]. */
    internal fun battery(b: Board, sq: Square, c: PieceColor): Boolean {
        val me = b.at(sq) ?: return false
        if (me.color != c) return false
        val t = me.type.lowercaseChar()
        if (t !in "bqr") return false
        for (d in listOf(1 to 1, 1 to -1, -1 to 1, -1 to -1, 1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
            val diag = d.first != 0 && d.second != 0
            if (!(t == 'q' || (t == 'b' && diag) || (t == 'r' && !diag))) continue
            var s = Square(sq.file + d.first, sq.rank + d.second)
            while (s.isValid()) {
                val p = b.at(s)
                if (p != null) {
                    if (p.color == c) {
                        val pt = p.type.lowercaseChar()
                        val fits = pt == 'q' || (pt == 'b' && diag) || (pt == 'r' && !diag)
                        if (fits && (pt == 'q' || t == 'q') && pointsAtEnemy(b, sq, s, d, c)) return true
                    }
                    break
                }
                s = Square(s.file + d.first, s.rank + d.second)
            }
        }
        return false
    }

    /** The battery's front piece looks on along the same line toward the enemy half or an enemy man. */
    private fun pointsAtEnemy(b: Board, a: Square, z: Square, d: Pair<Int, Int>, c: PieceColor): Boolean {
        // whichever of the two is further forward looks on
        val forward = if (((z.rank - a.rank) * c.up) >= 0) d else (-d.first to -d.second)
        val front = if (forward == d) z else a
        var s = Square(front.file + forward.first, front.rank + forward.second)
        var n = 0
        while (s.isValid()) {
            val p = b.at(s)
            if (p != null) return p.color != c
            n++; s = Square(s.file + forward.first, s.rank + forward.second)
        }
        return n >= 2 && forward.second * c.up > 0
    }

    private fun preventsCastling(bB: Board, afterNext: Board?, lm: LegalMove, f: MoveFacts, next: ChessMove?, opp: PieceColor): Boolean {
        fun rights(b: Board): String = b.fen.split(" ").getOrElse(2) { "-" }.filter { if (opp == PieceColor.WHITE) it.isUpperCase() else it.isLowerCase() }
        val before = rights(bB)
        if (before.isEmpty()) return false
        val afterMine = rights(f.after)
        if (afterMine.length < before.length && lm.captured == 'r') return true
        if (!f.check || next == null || next.isCastle || afterNext == null) return false
        return next.piece.lowercaseChar() == 'k' && rights(afterNext).isEmpty()
    }

    private fun outpost(b: Board, sq: Square, type: Char, me: PieceColor): Boolean {
        if (type != 'n' && type != 'b') return false
        val inEnemyHalf = if (me == PieceColor.WHITE) sq.rank in 3..5 else sq.rank in 2..4
        if (!inEnemyHalf || sq.file == 0 || sq.file == 7) return false
        if (b.attackers(sq, me).none { it.type == 'p' }) return false
        val opp = me.other()
        val chasers = b.men(opp).filter { it.type == 'p' && abs(it.sq.file - sq.file) == 1 &&
            (if (me == PieceColor.WHITE) it.sq.rank > sq.rank else it.sq.rank < sq.rank) }
        return chasers.isEmpty()
    }

    /** An enemy piece offered a trade (same value, our piece defended) and we stepped away to a safe square. */
    private fun avoidsTrade(bB: Board, bA: Board, lm: LegalMove, me: PieceColor): Boolean {
        val t = lm.piece.type.lowercaseChar()
        if (t !in "nbrq" || lm.captured != null) return false
        val x = Man(lm.from, lm.piece)
        val offer = bB.attackers(lm.from, me.other()).any { value(it.type) == value(t) } && bB.isDefended(x)
        return offer && bA.hanging(me).none { it.sq == lm.to } && bA.attackers(lm.to, me.other()).none { value(it.type) <= value(t) }
    }

    /** Doubled pawns (extra pawns on a file) plus isolated pawns. */
    internal fun pawnWeakness(b: Board, c: PieceColor): Int {
        val files = IntArray(8)
        b.men(c).filter { it.type == 'p' }.forEach { files[it.sq.file]++ }
        var w = 0
        for (fl in 0..7) {
            if (files[fl] > 1) w += files[fl] - 1
            if (files[fl] > 0 && (fl == 0 || files[fl - 1] == 0) && (fl == 7 || files[fl + 1] == 0)) w += files[fl]
        }
        return w
    }

    private fun pawnStorm(b: Board, lm: LegalMove, me: PieceColor, phase: GamePhase): Boolean {
        if (lm.piece.type.lowercaseChar() != 'p' || lm.captured != null || phase == GamePhase.ENDGAME) return false
        val ek = b.king(me.other()) ?: return false
        val mk = b.king(me) ?: return false
        if (ek.file in 3..4) return false
        if (abs(lm.to.file - ek.file) > 1) return false
        val advanced = if (me == PieceColor.WHITE) lm.to.rank >= 3 else lm.to.rank <= 4
        return advanced && abs(mk.file - lm.to.file) >= 2
    }

    private fun ladderMate(b: Board, to: Square, me: PieceColor): Boolean {
        val k = b.king(me.other()) ?: return false
        val heavy = b.men(me).filter { it.type == 'r' || it.type == 'q' }
        if (heavy.size < 2) return false
        val onRankEdge = k.rank == 0 || k.rank == 7
        val onFileEdge = k.file == 0 || k.file == 7
        if (onRankEdge && to.rank == k.rank) {
            val inner = if (k.rank == 0) 1 else 6
            if (heavy.any { it.sq != to && it.sq.rank == inner }) return true
        }
        if (onFileEdge && to.file == k.file) {
            val inner = if (k.file == 0) 1 else 6
            if (heavy.any { it.sq != to && it.sq.file == inner }) return true
        }
        return false
    }

    private fun newPasser(bB: Board, bA: Board, me: PieceColor): Boolean = bA.passers(me).size > bB.passers(me).size

    private fun rookBehindPasser(b: Board, lm: LegalMove, me: PieceColor, own: Boolean): Boolean {
        if (lm.to.file == lm.from.file && own) return false
        val side = if (own) me else me.other()
        for (p in b.passers(side)) {
            val ps = p.man.sq
            if (ps.file != lm.to.file) continue
            val pawnUp = side.up
            // own: rook behind its pawn (opposite the way the pawn runs); block: rook in front of the enemy pawn
            val behind = (lm.to.rank - ps.rank) * pawnUp < 0
            val inFront = (lm.to.rank - ps.rank) * pawnUp > 0
            val clear = between(lm.to, ps).none { b.at(it) != null }
            if (clear && ((own && behind) || (!own && inFront))) return true
        }
        return false
    }

    private fun protectedPassers(b: Board, me: PieceColor): Int =
        b.passers(me).count { p -> b.attackers(p.man.sq, me).any { it.type == 'p' } }
}
