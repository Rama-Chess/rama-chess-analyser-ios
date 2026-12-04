package com.ramachess.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ramachess.app.engine.ChessGame
import com.ramachess.app.engine.PieceColor
import com.ramachess.app.engine.Square
import com.ramachess.app.engine.StockfishEngine
import com.ramachess.app.i18n.t
import com.ramachess.app.ui.theme.*
import jcompat.lang.System
import jcompat.lang.format
import kotlin.concurrent.Volatile
import jcompat.lang.toByteArray

/**
 * "See what the bot is thinking" (owner, oct01): the thinking button in a bot game's header draws the
 * bot's view of the position on the board and says it in words -
 *   CYAN   = the engine's own moves in the line it is looking at,
 *   ORANGE = my moves in that line (what it expects from me),
 *   RED    = its threats: pieces of mine it can win right now,
 * numbered 1, 2, 3 in the order they would be played, with "I am thinking: you can play ..., then I play
 * ..., then you can play ..." beside the bot. One shot per position: a tap on the board, on the button again,
 * or any move of mine clears it.
 */
object BotThink {
    val CYAN = Color(0xF000D8FF)
    val CYAN_SOFT = Color(0x8C00D8FF)
    val ORANGE = Color(0xF0FF9500)
    val ORANGE_SOFT = Color(0x8CFF9500)
    val RED = Color(0xE6FF3B30)

    /** One move of the line: its notation and whose move it is. */
    data class Ply(val san: String, val byBot: Boolean)

    /** "I am thinking: you can play Nf3, then I play d5, then you can play c4." (owner's wording, oct01) */
    fun sentence(plies: List<Ply>): String =
        if (plies.isEmpty()) t("I am thinking…")
        else t("I am thinking: {0}", plies.mapIndexed { i, p ->
            (if (i > 0) t("then") + " " else "") + (if (p.byBot) t("I play {0}", p.san) else t("you can play {0}", p.san))
        }.joinToString(", ") + ".")

    /** The first moves of [pvUci] from [fen] in notation, each with its side. */
    fun plies(fen: String, pvUci: List<String>, botWhite: Boolean, n: Int = 3): List<Ply> = try {
        val g = ChessGame().apply { loadFen(fen) }
        val out = ArrayList<Ply>()
        for (u in pvUci.take(n)) {
            if (u.length < 4) break
            val f = Square.fromAlgebraic(u.substring(0, 2)) ?: break
            val to = Square.fromAlgebraic(u.substring(2, 4)) ?: break
            val byBot = (g.turn == PieceColor.WHITE) == botWhite
            if (!g.makeMove(f, to, u.getOrNull(4))) break
            out += Ply(g.moveHistory.last().san, byBot)
        }
        out
    } catch (_: Throwable) { emptyList() }


    /** A line's colour for its [i]-th move, when the side to move first is the bot ([botFirst]) or me. */
    fun sideColor(i: Int, botFirst: Boolean, soft: Boolean = false): Color {
        val bot = botFirst == (i % 2 == 0)
        return if (bot) (if (soft) CYAN_SOFT else CYAN) else (if (soft) ORANGE_SOFT else ORANGE)
    }

    private fun value(type: Char): Int = when (type.lowercaseChar()) { 'p' -> 1; 'n', 'b' -> 3; 'r' -> 5; 'q' -> 9; else -> 0 }

    fun arrow(uci: String?, color: Color, label: String? = null): BoardArrow? {
        if (uci == null || uci.length < 4) return null
        val f = Square.fromAlgebraic(uci.substring(0, 2)) ?: return null
        val to = Square.fromAlgebraic(uci.substring(2, 4)) ?: return null
        return BoardArrow(f, to, color, label)
    }

    /**
     * The engine's lines as arrows: line 1 = up to three plies numbered 1-2-3, each in its side's colour;
     * lines 2 and 3 = their first move, fainter. [botFirst] = it is the bot's turn in this position.
     */
    fun fromLines(lines: List<StockfishEngine.EngineLine>, botFirst: Boolean): List<BoardArrow> {
        val out = ArrayList<BoardArrow>()
        val sorted = lines.sortedBy { it.multipv }
        sorted.drop(1).take(2).forEach { l -> arrow(l.pvUci.firstOrNull(), sideColor(0, botFirst, soft = true))?.let { out += it } }
        // Drawn last-to-first so move 1 lies on top where arrows cross.
        sorted.firstOrNull()?.pvUci?.take(3)?.withIndex()?.reversed()?.forEach { (i, u) -> arrow(u, sideColor(i, botFirst), "${i + 1}")?.let { out += it } }
        return out
    }


    /**
     * The bot's threats in a standard position: captures its pieces could make right now that win
     * material (the piece is not defended, or is worth more than the taker). At most three, biggest first.
     */
    fun threats(g: ChessGame, botWhite: Boolean): List<BoardArrow> = try {
        val bot = if (botWhite) PieceColor.WHITE else PieceColor.BLACK
        val me = if (botWhite) PieceColor.BLACK else PieceColor.WHITE
        // The same position with the bot to move (en passant dropped: it belongs to the other side's move).
        val parts = g.getFen().split(" ").toMutableList()
        if (parts.size >= 4) { parts[1] = if (botWhite) "w" else "b"; parts[3] = "-" }
        val view = ChessGame().apply { loadFen(parts.joinToString(" ")) }
        if (view.isInCheck(me)) emptyList() else {
            val found = ArrayList<Pair<Int, BoardArrow>>()
            for (r in 0..7) for (f in 0..7) {
                val from = Square(f, r)
                val p = view.getPiece(from) ?: continue
                if (p.color != bot) continue
                for (to in view.getLegalMoves(from)) {
                    val victim = view.getPiece(to) ?: continue
                    if (victim.color != me) continue
                    val v = value(victim.type); if (v == 0) continue
                    if (v > value(p.type) || !view.isSquareAttacked(to, me)) found += v to BoardArrow(from, to, RED)
                }
            }
            found.sortedByDescending { it.first }.distinctBy { it.second.to }.take(3).map { it.second }
        }
    } catch (_: Throwable) { emptyList() }

    private fun Int.sq() = Square(this % 8, this / 8)


}

/**
 * Rama Chess Analyser: the engine's thinking is drawn on the phone; this counts the free looks per day
 * (30, owner dec04). Same API as the Rama Chess app's object.
 */
object BotThinkLimit {
    /** Owner dec04: "Make thinking 30 per day. Max unlimited." Free = 30 Thinking looks a day (local day), Pro = no limit. */
    const val FREE_PER_DAY = 30
    private const val P = "rama_think_limit"
    private var prefs: android.content.SharedPreferences? = null
    private val _left = kotlinx.coroutines.flow.MutableStateFlow(FREE_PER_DAY)
    val left: kotlinx.coroutines.flow.StateFlow<Int> = _left
    private fun today(): String = jcompat.time.LocalDate.now(jcompat.time.ZoneId.systemDefault()).toString()
    private fun used(): Int = prefs?.let { if (it.getString("day", "") == today()) it.getInt("used", 0) else 0 } ?: 0
    fun init(context: android.content.Context) {
        if (prefs == null) prefs = context.getSharedPreferences(P, android.content.Context.MODE_PRIVATE)
        _left.value = (FREE_PER_DAY - used()).coerceAtLeast(0)
    }
    fun unlimited(): Boolean = com.ramachess.app.data.SessionManager.isPremium
    /** One look (a new position); false = today's free looks are used up. */
    fun tryUse(): Boolean {
        if (unlimited()) return true
        val u = used()
        if (u >= FREE_PER_DAY) { _left.value = 0; return false }
        prefs?.edit()?.putString("day", today())?.putInt("used", u + 1)?.apply()
        _left.value = (FREE_PER_DAY - u - 1).coerceAtLeast(0)
        return true
    }
    fun usedUpMessage(bot: Boolean): String =
        com.ramachess.app.i18n.t("You used today's {0} free Thinking looks. Pro: unlimited.", "$FREE_PER_DAY")
}

