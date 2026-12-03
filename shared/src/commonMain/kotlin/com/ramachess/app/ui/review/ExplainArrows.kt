package com.ramachess.app.ui.review

import androidx.compose.ui.graphics.Color
import com.ramachess.app.engine.PieceColor
import com.ramachess.app.engine.Square
import com.ramachess.app.engine.StockfishEngine
import com.ramachess.app.engine.coach.Board
import com.ramachess.app.ui.components.BoardArrow

/**
 * Game Review "Explain" arrows (owner nov05: "also show more arrows, just like the YouTube arrows rule. User can adjust
 * the number of arrows"). Built only from the engine lines Explain already has, no new server call. The colours follow
 * video-to-pgn/ANALYSIS-RULES.md 8.1.1: orange = piece journeys / moves, cyan = a move named but not played (the
 * alternatives), blue = a multi-step plan route, red only on SQUARES; plus the app's green for the best move.
 *
 * Priority (the board shows the first [count]):
 *  1. the best move (green, "1")
 *  2. the server Thinking's first arrow (the one its words talk about)
 *  3. the opponent's reply in the best line (orange, "2")
 *  4. the 2nd best move (cyan)
 *  5. the best line's next own move - the plan (blue, "3")
 *  6. the 3rd best move (lighter cyan)
 *  then the best line's 4th move (orange, "4") and the rest of the Thinking arrows.
 */
object ExplainArrows {
    val ORANGE = Color(0xF2FF9800)
    val CYAN = Color(0xE600BCD4)
    val CYAN_LIGHT = Color(0x9900BCD4)
    val BLUE = Color(0xE62979FF)
    val RED_SQUARE = Color(0x66E53935)

    /** The choices the "Arrows" control offers. */
    val CHOICES = listOf(1, 2, 3, 4, 6)

    private fun sq(uci: String?): Pair<Square, Square>? {
        if (uci == null || uci.length < 4) return null
        val f = Square.fromAlgebraic(uci.take(2)) ?: return null
        val t = Square.fromAlgebraic(uci.substring(2, 4)) ?: return null
        return f to t
    }

    /** Every candidate arrow, best first (no two with the same from/to). */
    fun ranked(lines: List<StockfishEngine.EngineLine>, thinking: List<BoardArrow>, best: Color): List<BoardArrow> {
        val byPv = lines.sortedBy { it.multipv }
        val main = byPv.firstOrNull()?.pvUci.orEmpty()
        fun arrow(uci: String?, c: Color, label: String? = null) = sq(uci)?.let { BoardArrow(it.first, it.second, c, label) }
        val order = listOfNotNull(
            arrow(main.getOrNull(0), best, "1"),
            thinking.firstOrNull(),
            arrow(main.getOrNull(1), ORANGE, "2"),
            arrow(byPv.getOrNull(1)?.pvUci?.firstOrNull(), CYAN),
            arrow(main.getOrNull(2), BLUE, "3"),
            arrow(byPv.getOrNull(2)?.pvUci?.firstOrNull(), CYAN_LIGHT),
            arrow(main.getOrNull(3), ORANGE, "4"),
        ) + thinking.drop(1)
        val seen = HashSet<Pair<Square, Square>>()
        return order.filter { seen.add(it.from to it.to) }
    }

    /** The first [count] arrows by priority; the most important one is drawn last (on top). */
    fun pick(lines: List<StockfishEngine.EngineLine>, thinking: List<BoardArrow>, best: Color, count: Int): List<BoardArrow> =
        ranked(lines, thinking, best).take(count.coerceAtLeast(1)).reversed()

    /** Red squares under pieces of either side that can be taken for profit (loose, or attacked by something cheaper). */
    fun hanging(fen: String): Map<Square, Color> {
        val b = Board.of(fen) ?: return emptyMap()
        return (b.hanging(PieceColor.WHITE) + b.hanging(PieceColor.BLACK)).associate { it.sq to RED_SQUARE }
    }
}
