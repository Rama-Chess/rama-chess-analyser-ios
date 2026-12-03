package com.ramachess.app.engine.coach

/**
 * A move in words, for every coach sentence (owner, oct21: never "Kg5" or "Nxb3+" in the text):
 * "Kg5" -> "King to g5", "Nxb3+" -> "Knight takes on b3 with check", "e8=Q" -> "pawn to e8 and becomes a Queen",
 * "O-O" -> "castles short", "Rf2+" -> "Rook to f2 with check", "exd5" -> "pawn takes on d5".
 * A checkmate move drops its "#" (the sentences around it say "mate" themselves). UCI ("e2e4") reads
 * "e2 to e4". Anything it does not understand comes back as it was, without symbols.
 */
object SanWords {
    private val PIECES = mapOf('K' to "King", 'Q' to "Queen", 'R' to "Rook", 'B' to "Bishop", 'N' to "Knight")
    private val SAN = Regex("""^([KQRBN])?([a-h])?([1-8])?(x)?([a-h][1-8])(=?([QRBNqrbn]))?$""")
    private val UCI = Regex("""^([a-h][1-8])([a-h][1-8])([qrbn])?$""")

    fun words(raw: String): String {
        var s = raw.trim().trimEnd('!', '?').trim()
        if (s.isEmpty()) return s
        val mate = s.endsWith("#")
        val check = !mate && s.endsWith("+")
        s = s.trimEnd('+', '#')
        val core = when {
            s == "O-O-O" || s == "0-0-0" -> "castles long"
            s == "O-O" || s == "0-0" -> "castles short"
            else -> UCI.matchEntire(s)?.let { m ->
                "${m.groupValues[1]} to ${m.groupValues[2]}" + (m.groupValues[3].takeIf { it.isNotEmpty() }?.let { " and becomes a ${PIECES[it[0].uppercaseChar()]}" } ?: "")
            } ?: SAN.matchEntire(s)?.let { m ->
                val piece = m.groupValues[1].firstOrNull()?.let { PIECES[it] } ?: "pawn"
                val takes = m.groupValues[4].isNotEmpty()
                val sq = m.groupValues[5]
                val promo = m.groupValues[7].firstOrNull()?.let { PIECES[it.uppercaseChar()] }
                (if (takes) "$piece takes on $sq" else "$piece to $sq") + (promo?.let { " and becomes a $it" } ?: "")
            } ?: s.replace("=", "").replace("+", "").replace("#", "")
        }
        return core + if (check) " with check" else ""
    }
}
