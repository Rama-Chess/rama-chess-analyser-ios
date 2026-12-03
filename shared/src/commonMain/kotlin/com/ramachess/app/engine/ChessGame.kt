package com.ramachess.app.engine

data class ChessMove(
    val from: Square,
    val to: Square,
    val promotion: Char? = null,
    val piece: Char = ' ',
    val captured: Char? = null,
    val isEnPassant: Boolean = false,
    val isCastle: Boolean = false,
    val isCheck: Boolean = false,
    val san: String = ""
)

/**
 * Threefold repetition over a game kept as a list of FENs (start position first, one per move) - the
 * way the bot game keeps it. A position is the first four FEN fields (pieces, side to move, castling,
 * en passant), exactly [ChessGame]'s own rule. Needed because a bot game builds a fresh [ChessGame]
 * from the last FEN for every move, and a game loaded from a FEN has no memory of what came before:
 * its own [ChessGame.isThreefoldRepetition] could never fire there, so a perpetual check against a bot
 * simply never ended.
 */
fun isThreefoldInFens(fens: List<String>): Boolean {
    if (fens.size < 5) return false
    fun key(f: String) = f.split(" ").take(4).joinToString(" ")
    val last = key(fens.last())
    var n = 0
    for (i in fens.indices.reversed()) if (key(fens[i]) == last && ++n >= 3) return true
    return false
}

data class Square(val file: Int, val rank: Int) {
    val algebraic: String get() = "${"abcdefgh"[file]}${rank + 1}"
    fun isValid(): Boolean = file in 0..7 && rank in 0..7

    companion object {
        fun fromAlgebraic(s: String): Square? {
            if (s.length < 2) return null
            val file = s[0] - 'a'
            val rank = s[1] - '1'
            if (file !in 0..7 || rank !in 0..7) return null
            return Square(file, rank)
        }
    }
}

enum class PieceColor { WHITE, BLACK }

data class Piece(val type: Char, val color: PieceColor) {
    val symbol: Char get() = if (color == PieceColor.WHITE) type.uppercaseChar() else type.lowercaseChar()
}

class ChessGame {
    private var board = Array(8) { arrayOfNulls<Piece>(8) }
    var turn: PieceColor = PieceColor.WHITE; private set
    var moveHistory = mutableListOf<ChessMove>()
    private var castlingRights = "KQkq"
    private var enPassantSquare: Square? = null
    private var halfMoveClock = 0
    private var fullMoveNumber = 1

    /**
     * How many times each position has occurred, for the threefold-repetition rule.
     *
     * A "position" is NOT just the pieces: two positions are the same only if the same side is to move
     * AND the same castling rights AND the same en-passant possibility apply. That is exactly the first
     * four fields of a FEN — [positionKey] — so the move counters (fields 5 and 6) must be excluded, or
     * no two positions would ever compare equal and the rule could never fire.
     */
    private val positionCounts = HashMap<String, Int>()

    init { setupStartPosition() }

    /**
     * The repetition identity of the current position: board + side to move + castling + en passant.
     * The en-passant square counts only when a pawn can actually take there (FIDE 9.2): after any double
     * step the FEN names the square, so the same position reached again later - with no such capture
     * possible either time - read as "different" and the repetition was never seen. The FEN itself keeps
     * the square (engines accept both); only this key drops it.
     */
    private fun positionKey(): String {
        val parts = getFen().split(" ")
        val ep = if (enPassantSquare != null && epCapturable()) parts[3] else "-"
        return "${parts[0]} ${parts[1]} ${parts[2]} $ep"
    }

    /** True when the side to move has a pawn that can legally capture en passant right now. */
    private fun epCapturable(): Boolean {
        val ep = enPassantSquare ?: return false
        val r = if (turn == PieceColor.WHITE) ep.rank - 1 else ep.rank + 1
        if (r !in 0..7) return false
        for (df in intArrayOf(-1, 1)) {
            val f = ep.file + df
            if (f !in 0..7) continue
            val p = board[r][f] ?: continue
            if (p.type == 'p' && p.color == turn && !wouldBeInCheck(Square(f, r), ep, turn)) return true
        }
        return false
    }

    /** Count the position now on the board as having occurred once more. */
    private fun countPosition() {
        val k = positionKey()
        positionCounts[k] = (positionCounts[k] ?: 0) + 1
    }

    fun setupStartPosition() {
        loadFen("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1")
    }

    fun loadFen(fen: String) {
        board = Array(8) { arrayOfNulls(8) }
        moveHistory.clear()
        val parts = fen.split(" ")
        val position = parts[0]
        var rank = 7
        var file = 0
        for (c in position) {
            when {
                c == '/' -> { rank--; file = 0 }
                c.isDigit() -> file += c.digitToInt()
                else -> {
                    if (rank in 0..7 && file in 0..7) {
                        val color = if (c.isUpperCase()) PieceColor.WHITE else PieceColor.BLACK
                        board[rank][file] = Piece(c.lowercaseChar(), color)
                    }
                    file++
                }
            }
        }
        turn = if (parts.getOrNull(1) == "b") PieceColor.BLACK else PieceColor.WHITE
        castlingRights = parts.getOrNull(2) ?: "-"
        if (castlingRights == "-") castlingRights = ""
        enPassantSquare = parts.getOrNull(3)?.let { if (it != "-") Square.fromAlgebraic(it) else null }
        halfMoveClock = parts.getOrNull(4)?.toIntOrNull() ?: 0
        fullMoveNumber = parts.getOrNull(5)?.toIntOrNull() ?: 1
        // Loading a position starts its repetition history over: this position has now occurred once,
        // and whatever came before belongs to a game we are no longer playing. (Replaying a game move
        // by move — which is how the online board is rebuilt — therefore counts every position properly,
        // because loadFen happens once at the start and makeMove counts the rest.)
        positionCounts.clear()
        countPosition()
    }

    fun getFen(): String {
        val sb = StringBuilder()
        for (rank in 7 downTo 0) {
            var empty = 0
            for (file in 0..7) {
                val piece = board[rank][file]
                if (piece == null) { empty++ }
                else {
                    if (empty > 0) { sb.append(empty); empty = 0 }
                    sb.append(piece.symbol)
                }
            }
            if (empty > 0) sb.append(empty)
            if (rank > 0) sb.append('/')
        }
        val cr = castlingRights.ifEmpty { "-" }
        val ep = enPassantSquare?.algebraic ?: "-"
        sb.append(" ${if (turn == PieceColor.WHITE) "w" else "b"} $cr $ep $halfMoveClock $fullMoveNumber")
        return sb.toString()
    }

    fun getPiece(square: Square): Piece? {
        if (!square.isValid()) return null
        return board[square.rank][square.file]
    }

    fun getLegalMoves(square: Square): List<Square> {
        if (!square.isValid()) return emptyList()
        val piece = board[square.rank][square.file] ?: return emptyList()
        if (piece.color != turn) return emptyList()
        return try { generateLegalMoves(square, piece) } catch (_: Exception) { emptyList() }
    }

    private fun generateLegalMoves(from: Square, piece: Piece): List<Square> {
        val pseudoMoves = when (piece.type) {
            'p' -> generatePawnMoves(from, piece.color)
            'n' -> generateKnightMoves(from, piece.color)
            'b' -> generateSlidingMoves(from, piece.color, listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1))
            'r' -> generateSlidingMoves(from, piece.color, listOf(0 to -1, 0 to 1, -1 to 0, 1 to 0))
            'q' -> generateSlidingMoves(from, piece.color, listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1, 0 to -1, 0 to 1, -1 to 0, 1 to 0))
            'k' -> generateKingMoves(from, piece.color)
            else -> emptyList()
        }
        return pseudoMoves.filter { to ->
            // Castling targets are validated inside generateKingMoves (full king path), so the
            // generic from->to in-check simulation (which doesn't model the rook move / real king
            // landing square for Chess960 king-to-rook) is skipped for them.
            to.isValid() && (isKingCastleMove(piece, from, to) || !wouldBeInCheck(from, to, piece.color))
        }
    }

    private fun generatePawnMoves(from: Square, color: PieceColor): List<Square> {
        val moves = mutableListOf<Square>()
        val dir = if (color == PieceColor.WHITE) 1 else -1
        val startRank = if (color == PieceColor.WHITE) 1 else 6
        val oneRank = from.rank + dir
        if (oneRank !in 0..7) return moves
        if (board[oneRank][from.file] == null) {
            moves.add(Square(from.file, oneRank))
            if (from.rank == startRank) {
                val twoRank = from.rank + 2 * dir
                if (twoRank in 0..7 && board[twoRank][from.file] == null) {
                    moves.add(Square(from.file, twoRank))
                }
            }
        }
        for (df in listOf(-1, 1)) {
            val cf = from.file + df
            if (cf !in 0..7 || oneRank !in 0..7) continue
            val target = board[oneRank][cf]
            if (target != null && target.color != color) moves.add(Square(cf, oneRank))
            if (enPassantSquare == Square(cf, oneRank)) moves.add(Square(cf, oneRank))
        }
        return moves
    }

    private fun generateKnightMoves(from: Square, color: PieceColor): List<Square> {
        val offsets = listOf(-2 to -1, -2 to 1, -1 to -2, -1 to 2, 1 to -2, 1 to 2, 2 to -1, 2 to 1)
        return offsets.mapNotNull { (df, dr) ->
            val f = from.file + df; val r = from.rank + dr
            if (f in 0..7 && r in 0..7) {
                val target = board[r][f]
                if (target == null || target.color != color) Square(f, r) else null
            } else null
        }
    }

    private fun generateSlidingMoves(from: Square, color: PieceColor, directions: List<Pair<Int, Int>>): List<Square> {
        val moves = mutableListOf<Square>()
        for ((df, dr) in directions) {
            var f = from.file + df; var r = from.rank + dr
            while (f in 0..7 && r in 0..7) {
                val target = board[r][f]
                if (target == null) { moves.add(Square(f, r)) }
                else { if (target.color != color) moves.add(Square(f, r)); break }
                f += df; r += dr
            }
        }
        return moves
    }

    private fun generateKingMoves(from: Square, color: PieceColor): List<Square> {
        val moves = mutableListOf<Square>()
        for (df in -1..1) for (dr in -1..1) {
            if (df == 0 && dr == 0) continue
            val f = from.file + df; val r = from.rank + dr
            if (f in 0..7 && r in 0..7) {
                val target = board[r][f]
                if (target == null || target.color != color) moves.add(Square(f, r))
            }
        }
        val rank = if (color == PieceColor.WHITE) 0 else 7
        val kc = if (color == PieceColor.WHITE) 'K' else 'k'
        val qc = if (color == PieceColor.WHITE) 'Q' else 'q'
        // Castling — supports standard chess AND Chess960. The target square is the king's g/c-file
        // for a standard king-on-e position (so existing UX is unchanged), otherwise the castling
        // rook's square (the Chess960 "king-to-rook" convention).
        if (from.rank == rank && !isInCheck(color)) {
            // Chess960 (sep30 fix): the king may ALSO go straight to its castling square (g/c-file) when
            // that is 2+ files away - that is how most people castle; onto the rook still works too.
            if (kc in castlingRights) {
                val rf = castlingRookFile(color, from.file, kingside = true)
                if (rf != null && canCastleGeneric(color, from.file, rf, kingside = true)) {
                    moves.add(Square(if (from.file == 4 && rf == 7) 6 else rf, rank))
                    if (6 != rf && kotlin.math.abs(6 - from.file) >= 2) moves.add(Square(6, rank))
                }
            }
            if (qc in castlingRights) {
                val rf = castlingRookFile(color, from.file, kingside = false)
                if (rf != null && canCastleGeneric(color, from.file, rf, kingside = false)) {
                    moves.add(Square(if (from.file == 4 && rf == 0) 2 else rf, rank))
                    if (2 != rf && kotlin.math.abs(2 - from.file) >= 2) moves.add(Square(2, rank))
                }
            }
        }
        return moves.distinct()
    }

    private fun backRankOf(color: PieceColor) = if (color == PieceColor.WHITE) 0 else 7

    /** File of the castling rook on the given side: the rook furthest toward the edge past the king. */
    private fun castlingRookFile(color: PieceColor, kingFile: Int, kingside: Boolean): Int? {
        val rank = backRankOf(color)
        val files = if (kingside) (kingFile + 1..7) else (kingFile - 1 downTo 0)
        var found: Int? = null
        for (f in files) {
            val p = board[rank][f] ?: continue
            if (p.type == 'r' && p.color == color) found = f
        }
        return found
    }

    private fun inclusive(a: Int, b: Int): IntRange = if (a <= b) a..b else b..a

    /** Castling legality: king's path safe from check and all transit squares (king + rook) empty. */
    private fun canCastleGeneric(color: PieceColor, kingFrom: Int, rookFrom: Int, kingside: Boolean): Boolean {
        val rank = backRankOf(color)
        val kingTo = if (kingside) 6 else 2
        val rookTo = if (kingside) 5 else 3
        for (f in inclusive(kingFrom, kingTo)) if (isSquareAttackedBy(Square(f, rank), color)) return false
        for (f in (inclusive(kingFrom, kingTo) + inclusive(rookFrom, rookTo)).toSet()) {
            if (f == kingFrom || f == rookFrom) continue
            if (board[rank][f] != null) return false
        }
        return true
    }

    /** True if this king move is castling (standard 2-square, or Chess960 king-onto-own-rook). */
    private fun isKingCastleMove(piece: Piece, from: Square, to: Square): Boolean {
        if (piece.type != 'k' || from.rank != to.rank) return false
        if (from.file == 4 && kotlin.math.abs(to.file - from.file) == 2) return true
        if (from.rank == backRankOf(piece.color) && (to.file == 6 || to.file == 2) && kotlin.math.abs(to.file - from.file) >= 2) return true
        val tp = board[to.rank][to.file]
        return tp != null && tp.type == 'r' && tp.color == piece.color
    }

    private fun wouldBeInCheck(from: Square, to: Square, color: PieceColor): Boolean {
        if (!from.isValid() || !to.isValid()) return true
        val savedPieces = Array(8) { r -> Array(8) { f -> board[r][f] } }
        val savedEp = enPassantSquare
        board[to.rank][to.file] = board[from.rank][from.file]
        board[from.rank][from.file] = null
        if (board[to.rank][to.file]?.type == 'p' && to == savedEp) {
            val cr = if (color == PieceColor.WHITE) to.rank - 1 else to.rank + 1
            if (cr in 0..7) board[cr][to.file] = null
        }
        val inCheck = isInCheck(color)
        for (r in 0..7) for (f in 0..7) board[r][f] = savedPieces[r][f]
        return inCheck
    }

    /** True if [sq] is attacked by any [byColor] piece. */
    fun isSquareAttacked(sq: Square, byColor: PieceColor): Boolean {
        if (!sq.isValid()) return false
        val defender = if (byColor == PieceColor.WHITE) PieceColor.BLACK else PieceColor.WHITE
        return isSquareAttackedBy(sq, defender)
    }

    fun isInCheck(color: PieceColor): Boolean {
        val kingSquare = findKing(color) ?: return false
        return isSquareAttackedBy(kingSquare, color)
    }

    private fun findKing(color: PieceColor): Square? {
        for (r in 0..7) for (f in 0..7) {
            val p = board[r][f]
            if (p != null && p.type == 'k' && p.color == color) return Square(f, r)
        }
        return null
    }

    private fun isSquareAttackedBy(sq: Square, defenderColor: PieceColor): Boolean {
        val attacker = if (defenderColor == PieceColor.WHITE) PieceColor.BLACK else PieceColor.WHITE
        for (r in 0..7) for (f in 0..7) {
            val piece = board[r][f] ?: continue
            if (piece.color != attacker) continue
            val from = Square(f, r)
            when (piece.type) {
                'p' -> {
                    val dir = if (piece.color == PieceColor.WHITE) 1 else -1
                    val ar = from.rank + dir
                    if (ar == sq.rank && (from.file - 1 == sq.file || from.file + 1 == sq.file)) return true
                }
                'n' -> {
                    val df = kotlin.math.abs(from.file - sq.file)
                    val dr = kotlin.math.abs(from.rank - sq.rank)
                    if ((df == 1 && dr == 2) || (df == 2 && dr == 1)) return true
                }
                'b' -> { if (slidingAttacks(from, sq, listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1))) return true }
                'r' -> { if (slidingAttacks(from, sq, listOf(0 to -1, 0 to 1, -1 to 0, 1 to 0))) return true }
                'q' -> { if (slidingAttacks(from, sq, listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1, 0 to -1, 0 to 1, -1 to 0, 1 to 0))) return true }
                'k' -> {
                    if (kotlin.math.abs(from.file - sq.file) <= 1 && kotlin.math.abs(from.rank - sq.rank) <= 1) return true
                }
            }
        }
        return false
    }

    private fun slidingAttacks(from: Square, target: Square, dirs: List<Pair<Int, Int>>): Boolean {
        for ((df, dr) in dirs) {
            var f = from.file + df; var r = from.rank + dr
            while (f in 0..7 && r in 0..7) {
                if (f == target.file && r == target.rank) return true
                if (board[r][f] != null) break
                f += df; r += dr
            }
        }
        return false
    }

    fun makeMove(from: Square, to: Square, promotion: Char? = null): Boolean {
        if (!from.isValid() || !to.isValid()) return false
        val piece = board[from.rank][from.file] ?: return false
        if (piece.color != turn) return false

        val legal = getLegalMoves(from)
        if (to !in legal) return false

        // A promotion piece only where a pawn really promotes, and only one of q/r/b/n (lower-case):
        // anything else ('Q' from a UCI string, 'k', a stray letter) used to be put on the board as is.
        val promo: Char? = if (piece.type == 'p' && (to.rank == 0 || to.rank == 7))
            (promotion?.lowercaseChar()?.takeIf { it in "qrbn" } ?: 'q') else null

        val toPiece = board[to.rank][to.file]
        val isKingToRook = piece.type == 'k' && toPiece != null && toPiece.type == 'r' && toPiece.color == piece.color
        val isCastle = piece.type == 'k' && (isKingToRook || (from.rank == backRankOf(piece.color) && to.rank == from.rank &&
            (to.file == 6 || to.file == 2) && kotlin.math.abs(to.file - from.file) >= 2))
        val isEp = piece.type == 'p' && to == enPassantSquare
        val captured = if (isCastle) null else toPiece
        val castleKingside = if (isKingToRook) to.file > from.file else to.file == 6
        val sanBase = computeSanBase(from, to, piece, captured != null || isEp, isCastle, castleKingside, promo)
        // Chess960: a castling rook taken on its home square takes its side's right with it. Only the
        // CORNERS were handled below, so with the rook on (say) g1 the right stayed in the FEN after the
        // rook was gone - and Stockfish, told "K" with no rook there, reads garbage (it scans the rank for
        // a rook that is not there) and the bot fell back to its emergency moves for the rest of the game.
        // Looked up now, before the board changes.
        val lostRight: Char? = if (captured != null && captured.type == 'r' && to.rank == backRankOf(captured.color)) {
            val kf = findKing(captured.color)?.takeIf { it.rank == to.rank }?.file
            when {
                kf == null -> null
                to.file > kf && castlingRookFile(captured.color, kf, kingside = true) == to.file -> if (captured.color == PieceColor.WHITE) 'K' else 'k'
                to.file < kf && castlingRookFile(captured.color, kf, kingside = false) == to.file -> if (captured.color == PieceColor.WHITE) 'Q' else 'q'
                else -> null
            }
        } else null
        // A rook leaving the back rank takes its side's right with it - but ONLY the castling rook. Decided
        // before the board changes: with the rook already gone from `from`, castlingRookFile could not tell
        // the castling rook from any other rook, so Ra1-a3-f3-f1 and then Rf1-f2 wrongly removed "K".
        val rookRightLost: Char? = if (piece.type == 'r' && from.rank == backRankOf(piece.color)) {
            val kf = findKing(piece.color)?.takeIf { it.rank == from.rank }?.file
            when {
                kf == null -> null
                from.file > kf && castlingRookFile(piece.color, kf, kingside = true) == from.file -> if (piece.color == PieceColor.WHITE) 'K' else 'k'
                from.file < kf && castlingRookFile(piece.color, kf, kingside = false) == from.file -> if (piece.color == PieceColor.WHITE) 'Q' else 'q'
                else -> null
            }
        } else null

        if (isCastle) {
            // Move both king and rook to their fixed castling squares (works for standard + Chess960).
            val rank = from.rank
            // The castling rook is not always in the corner (Chess960): find it, don't assume a1/h1.
            val rookFrom = if (isKingToRook) to.file else castlingRookFile(piece.color, from.file, castleKingside) ?: if (castleKingside) 7 else 0
            val rook = board[rank][rookFrom]
            board[from.rank][from.file] = null
            board[rank][rookFrom] = null
            board[rank][if (castleKingside) 6 else 2] = piece
            board[rank][if (castleKingside) 5 else 3] = rook
        } else {
            board[to.rank][to.file] = if (promo != null) Piece(promo, piece.color) else piece
            board[from.rank][from.file] = null
            if (isEp) {
                val cr = if (turn == PieceColor.WHITE) to.rank - 1 else to.rank + 1
                if (cr in 0..7) board[cr][to.file] = null
            }
        }

        enPassantSquare = if (piece.type == 'p' && kotlin.math.abs(to.rank - from.rank) == 2)
            Square(from.file, (from.rank + to.rank) / 2) else null

        if (piece.type == 'k') {
            if (turn == PieceColor.WHITE) castlingRights = castlingRights.replace("K", "").replace("Q", "")
            else castlingRights = castlingRights.replace("k", "").replace("q", "")
        }
        if (from == Square(0, 0) || to == Square(0, 0)) castlingRights = castlingRights.replace("Q", "")
        if (from == Square(7, 0) || to == Square(7, 0)) castlingRights = castlingRights.replace("K", "")
        if (from == Square(0, 7) || to == Square(0, 7)) castlingRights = castlingRights.replace("q", "")
        if (from == Square(7, 7) || to == Square(7, 7)) castlingRights = castlingRights.replace("k", "")
        if (lostRight != null) castlingRights = castlingRights.replace(lostRight.toString(), "")
        // Chess960: the castling rook leaving its back-rank home clears its side's right (see rookRightLost).
        if (rookRightLost != null) castlingRights = castlingRights.replace(rookRightLost.toString(), "")

        halfMoveClock = if (piece.type == 'p' || captured != null) 0 else halfMoveClock + 1
        if (turn == PieceColor.BLACK) fullMoveNumber++

        val moverWasWhite = turn == PieceColor.WHITE
        turn = if (turn == PieceColor.WHITE) PieceColor.BLACK else PieceColor.WHITE
        // After the move, the opponent (now `turn`) may be in check / checkmated.
        val suffix = when {
            isCheckmate() -> "#"
            isInCheck(turn) -> "+"
            else -> ""
        }
        val san = sanBase + suffix
        val check = suffix.isNotEmpty()
        moveHistory.add(ChessMove(from, to, promo, piece.type, captured?.type, isEp, isCastle, check, san))
        // Count the position this move produced — after `turn` has flipped, so the key reflects whose
        // move it now is (a position with the other side to move is a DIFFERENT position).
        countPosition()
        return true
    }

    /** Builds SAN without the +/# suffix, using the pre-move board state. */
    private fun computeSanBase(
        from: Square, to: Square, piece: Piece, isCapture: Boolean, isCastle: Boolean, castleKingside: Boolean, promotion: Char?
    ): String {
        if (isCastle) return if (castleKingside) "O-O" else "O-O-O"
        val sb = StringBuilder()
        if (piece.type == 'p') {
            if (isCapture) sb.append("abcdefgh"[from.file]).append('x')
            sb.append(to.algebraic)
            if (to.rank == 0 || to.rank == 7) sb.append('=').append((promotion ?: 'q').uppercaseChar())
        } else {
            sb.append(piece.type.uppercaseChar())
            // Disambiguation: other same-type, same-color pieces that can also reach `to`.
            val others = mutableListOf<Square>()
            for (r in 0..7) for (f in 0..7) {
                if (r == from.rank && f == from.file) continue
                val p = board[r][f] ?: continue
                if (p.type == piece.type && p.color == piece.color) {
                    if (to in try { generateLegalMoves(Square(f, r), p) } catch (_: Exception) { emptyList() }) {
                        others.add(Square(f, r))
                    }
                }
            }
            if (others.isNotEmpty()) {
                val sameFile = others.any { it.file == from.file }
                val sameRank = others.any { it.rank == from.rank }
                when {
                    !sameFile -> sb.append("abcdefgh"[from.file])
                    !sameRank -> sb.append(('1' + from.rank))
                    else -> sb.append("abcdefgh"[from.file]).append(('1' + from.rank))
                }
            }
            if (isCapture) sb.append('x')
            sb.append(to.algebraic)
        }
        return sb.toString()
    }

    /** Applies a move given in SAN (e.g. "Nf3", "exd5", "O-O", "e8=Q+"). Returns false if illegal. */
    fun moveBySan(raw: String): Boolean {
        val target = raw.trim().trimEnd('!', '?').removeSuffix("#").removeSuffix("+")
        if (target.isEmpty()) return false
        val promo = if ('=' in raw) raw.substringAfter('=').firstOrNull()?.lowercaseChar() else null
        for (r in 0..7) for (f in 0..7) {
            val p = board[r][f] ?: continue
            if (p.color != turn) continue
            val from = Square(f, r)
            for (to in getLegalMoves(from)) {
                val trial = ChessGame().apply { loadFen(this@ChessGame.getFen()) }
                if (trial.makeMove(from, to, promo)) {
                    val san = trial.moveHistory.last().san.trimEnd('!', '?').removeSuffix("#").removeSuffix("+")
                    if (san == target) return makeMove(from, to, promo)
                }
            }
        }
        return false
    }

    /** Loads either a FEN (single line with '/') or PGN movetext, returning true on success. */
    fun loadPgnOrFen(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty()) return false
        // FEN: a token containing '/' and rank digits.
        val firstLine = t.lines().firstOrNull { it.contains('/') && !it.startsWith("[") }
        if (firstLine != null && firstLine.split(" ").firstOrNull()?.contains('/') == true && !t.contains("1.")) {
            return try { loadFen(firstLine.trim()); true } catch (_: Exception) { false }
        }
        // PGN: strip headers, comments, NAGs, result, move numbers; apply SAN tokens.
        setupStartPosition()
        // Only real header lines ([Tag "value"]) are dropped - see GameTree.loadPgnTree: a wrapped
        // comment line that merely begins with "[%cal"/"[%csl" must stay, or its closing brace is
        // lost and the moves after it are swallowed.
        val headerLine = Regex("^\\s*\\[[A-Za-z0-9_]+\\s+\".*\"\\]\\s*$")
        val body = t.lines().filterNot { headerLine.matches(it) }.joinToString(" ")
            .replace(Regex("\\{[^}]*\\}"), " ")
            .replace(Regex("\\([^)]*\\)"), " ")
            .replace(Regex("\\$\\d+"), " ")
            .replace(Regex("\\d+\\.(\\.\\.)?"), " ")
            .replace("1-0", " ").replace("0-1", " ").replace("1/2-1/2", " ").replace("*", " ")
        var applied = 0
        for (tok in body.split(Regex("\\s+"))) {
            val s = tok.trim()
            if (s.isEmpty()) continue
            if (moveBySan(s)) applied++ else break
        }
        return applied > 0
    }

    /** Standard movetext, e.g. "1. e4 e5 2. Nf3 Nc6". */
    fun toPgnMovetext(): String {
        val sb = StringBuilder()
        moveHistory.forEachIndexed { i, m ->
            if (i % 2 == 0) sb.append("${i / 2 + 1}. ")
            sb.append(m.san.ifEmpty { "${m.from.algebraic}${m.to.algebraic}" }).append(' ')
        }
        return sb.toString().trim()
    }

    fun isCheckmate(): Boolean = isInCheck(turn) && !hasLegalMoves()
    fun isStalemate(): Boolean = !isInCheck(turn) && !hasLegalMoves()

    /**
     * The same position reached three times — a draw, and the rule that ends every perpetual check and
     * every shuffling endgame. Without it those games simply never ended: nothing here could stop two
     * players repeating forever, and the 50-move clock resets on any pawn move or capture, so it is no
     * backstop at all against a repetition.
     *
     * Automatic, as on lichess (FIDE lets a player *claim* at three and forces it at five; every online
     * board just draws). Positions differ if the side to move, the castling rights or the en-passant
     * square differ — see [positionKey].
     */
    fun isThreefoldRepetition(): Boolean = (positionCounts[positionKey()] ?: 0) >= 3

    /**
     * Neither side can possibly deliver mate, so the game is drawn however long it runs: K v K,
     * K+minor v K, and K+B v K+B with both bishops on one colour. Anything with a pawn, rook or queen
     * can still mate. Without this a bare-kings position played on until the clock ran out and someone
     * "lost" a game that could not be won.
     */
    fun isInsufficientMaterial(): Boolean {
        val pieces = ArrayList<Pair<Piece, Square>>(4)
        for (r in 0..7) for (f in 0..7) board[r][f]?.let {
            if (it.type == 'p' || it.type == 'r' || it.type == 'q') return false   // mate is still possible
            pieces.add(it to Square(f, r))
        }
        val nonKings = pieces.filter { it.first.type != 'k' }
        if (nonKings.isEmpty()) return true                     // K v K
        if (nonKings.size == 1) return true                     // K+B v K or K+N v K
        // Only bishops left, all on ONE square colour - K+B v K+B, K+B+B v K (two same-coloured bishops,
        // one of them a promoted one), any number of them: they can never attack the other colour, so
        // no king can ever be mated. Bishops on both colours, or any knight beside them, can still mate.
        if (nonKings.all { it.first.type == 'b' }) {
            return nonKings.map { (it.second.file + it.second.rank) % 2 }.toSet().size == 1
        }
        return false
    }

    fun isDraw(): Boolean =
        isStalemate() || halfMoveClock >= 100 || isThreefoldRepetition() || isInsufficientMaterial()
    fun isGameOver(): Boolean = isCheckmate() || isDraw()

    private fun hasLegalMoves(): Boolean {
        for (r in 0..7) for (f in 0..7) {
            val piece = board[r][f] ?: continue
            if (piece.color != turn) continue
            if (getLegalMoves(Square(f, r)).isNotEmpty()) return true
        }
        return false
    }

    fun reset() { setupStartPosition() }
    // The repetition counts must come across too: loadFen deliberately resets them (it is starting a new
    // game), so a copy that only carried the FEN would forget every earlier occurrence and quietly
    // disagree with the game it was copied from about whether a position is a draw.
    fun copy(): ChessGame = ChessGame().apply {
        loadFen(this@ChessGame.getFen())
        moveHistory = this@ChessGame.moveHistory.toMutableList()
        positionCounts.clear(); positionCounts.putAll(this@ChessGame.positionCounts)
    }
}
