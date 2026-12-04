package com.ramachess.app.ui.components

import androidx.compose.ui.graphics.Color
import com.ramachess.app.engine.ChessGame
import com.ramachess.app.engine.PieceColor
import com.ramachess.app.engine.Square
import com.ramachess.app.engine.StockfishEngine
import com.ramachess.app.i18n.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import jcompat.lang.synchronized
import jcompat.util.LinkedHashMap

/**
 * "Thinking" in the Analyser (owner, oct22). The app only reports the FACTS of the engine's lines
 * (which piece moves where, captures, checks); the server (api/think-art.php) decides what is drawn
 * and said and sends back the arrows, the squares and the words. Nothing of that is in the app
 * (owner: "even after the app is decompiled, nobody should get the thing").
 */
object AnalyserThink {
    private const val API = "https://ramachess.com/api/think-art.php"

    data class Art(val arrows: List<BoardArrow>, val squares: Map<Square, Color>, val text: String)

    /** The server's answer: the art, or [limited] = today's free looks are used up. [left] = looks left (null = Premium). */
    data class Reply(val art: Art?, val left: Int?, val premium: Boolean, val limited: Boolean)

    /**
     * The player's Thinking settings (owner, oct22, Analyser settings): how many arrows (3-5, default 3),
     * how long the words are (short = notation, medium / full = full move names) and their tone.
     * Only the choice is kept here; the words themselves are made on the server.
     */
    object Prefs {
        private const val P = "rama_think_prefs"
        var arrows by androidx.compose.runtime.mutableIntStateOf(3); private set
        var length by androidx.compose.runtime.mutableStateOf("short"); private set
        var tone by androidx.compose.runtime.mutableStateOf("natural"); private set
        private var loaded = false
        fun load(ctx: android.content.Context) {
            if (loaded) return
            loaded = true
            val sp = ctx.getSharedPreferences(P, android.content.Context.MODE_PRIVATE)
            arrows = sp.getInt("arrows", 3).coerceIn(3, 5); length = sp.getString("length", "short") ?: "short"; tone = sp.getString("tone", "natural") ?: "natural"
        }
        private fun save(ctx: android.content.Context) = ctx.getSharedPreferences(P, android.content.Context.MODE_PRIVATE).edit()
            .putInt("arrows", arrows).putString("length", length).putString("tone", tone).apply()
        fun setArrows(ctx: android.content.Context, n: Int) { arrows = n.coerceIn(3, 5); save(ctx) }
        fun setLength(ctx: android.content.Context, v: String) { length = v; save(ctx) }
        fun setTone(ctx: android.content.Context, v: String) { tone = v; save(ctx) }
    }

    /** Looks left today: always null in the Analyser (no counter, the thinking is made on the phone). */
    var lastLeft by androidx.compose.runtime.mutableStateOf<Int?>(null)

    // The same line asked twice (moving back and forth) is answered from here.
    private val cache = object : LinkedHashMap<String, Art>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Art>) = size > 60
    }

    private val CYAN = Color(0xF000D8FF)
    private val CYAN_SOFT = Color(0x8C00D8FF)
    private val ORANGE = Color(0xF0FF9500)
    private val SQ_MOVE = Color(0x5500D8FF)
    private val SQ_TAKE = Color(0x55FF3B30)

    private class Step(val san: String, val from: Square, val to: Square, val piece: Char, val captured: Char?,
                       val castle: Boolean, val kingside: Boolean, val check: Boolean, val mate: Boolean, val promo: Char?, val white: Boolean)

    private fun steps(fen: String, pv: List<String>, max: Int): List<Step> {
        val out = ArrayList<Step>()
        try {
            val g = ChessGame().apply { loadFen(fen) }
            for (u in pv.take(max)) {
                if (u.length < 4) break
                val f = Square.fromAlgebraic(u.substring(0, 2)) ?: break
                val to = Square.fromAlgebraic(u.substring(2, 4)) ?: break
                val white = g.turn == PieceColor.WHITE
                if (!g.makeMove(f, to, u.getOrNull(4))) break
                val m = g.moveHistory.last()
                out += Step(m.san, f, to, m.piece.lowercaseChar(), m.captured?.lowercaseChar(), m.isCastle, to.file == 6,
                    m.isCheck, m.san.endsWith("#"), m.promotion?.lowercaseChar(), white)
            }
        } catch (_: Throwable) {}
        return out
    }

    private fun pieceName(c: Char): String = when (c) {
        'n' -> t("Knight"); 'b' -> t("Bishop"); 'r' -> t("Rook"); 'q' -> t("Queen"); 'k' -> t("King"); else -> t("Pawn") }

    /** "Knight to f3", "Bishop takes c3, check", "Castles short" - or the notation for the short style. */
    private fun say(s: Step, words: Boolean): String {
        if (!words) return s.san
        val base = when {
            s.castle -> if (s.kingside) t("Castles short") else t("Castles long")
            s.captured != null -> t("{0} takes {1}", pieceName(s.piece), s.to.algebraic)
            else -> t("{0} to {1}", pieceName(s.piece), s.to.algebraic)
        }
        val promo = s.promo?.let { ", " + t("promotes to a {0}", pieceName(it).lowercase()) } ?: ""
        val chk = if (s.mate) ", " + t("checkmate") else if (s.check) ", " + t("check") else ""
        return base + promo + chk
    }

    private fun verdict(l: StockfishEngine.EngineLine): String {
        l.mateWhite?.let { m ->
            return if (m == 0) t("It is checkmate.") else t("{0} mates in {1}.", if (m > 0) t("White") else t("Black"), kotlin.math.abs(m))
        }
        val cp = l.cpWhite ?: return ""
        val side = if (cp > 0) t("White") else t("Black")
        val a = kotlin.math.abs(cp)
        return when {
            a < 30 -> t("The position is equal.")
            a < 90 -> t("{0} is slightly better.", side)
            a < 220 -> t("{0} is better.", side)
            a < 500 -> t("{0} is clearly better.", side)
            else -> t("{0} is winning.", side)
        }
    }

    private fun opener(tone: String, n: Int): String {
        val pick = { list: List<String> -> list[n % list.size] }
        return when (tone) {
            "arrogant" -> pick(listOf(t("Too easy."), t("Obviously."), t("I saw this long ago."), t("Child's play.")))
            "attitude" -> pick(listOf(t("Watch this."), t("Here is the plan."), t("No mercy."), t("Let's go.")))
            "friendly" -> pick(listOf(t("Here is a nice idea."), t("Let's look together."), t("Good position to think about."), t("Have a look at this.")))
            else -> ""
        }
    }

    /**
     * The Analyser's Thinking (owner dec04 "Enable thinking mode"): made here on the phone from the engine's own lines -
     * works offline, no login, no daily counter. Arrows 1..N = the best line (cyan = the side to move, orange = the
     * reply), the 2nd and 3rd lines' first move fainter; words = who stands better + the line (notation or words).
     */
    @Suppress("UNUSED_PARAMETER")
    suspend fun fetch(fen: String, lines: List<StockfishEngine.EngineLine>, round: Int, device: String): Reply? = withContext(Dispatchers.Default) {
        val sorted = lines.sortedBy { it.multipv }
        val best = sorted.firstOrNull() ?: return@withContext null
        val key = fen + "|" + Prefs.arrows + Prefs.length + Prefs.tone + "|" + sorted.take(3).joinToString(";") { it.pvUci.take(8).joinToString(" ") + "/" + it.scoreText }
        synchronized(cache) { cache[key] }?.let { return@withContext Reply(it, null, true, false) }
        // a new look counts for a free user (30 a day, owner dec04); a position seen before is free
        if (!BotThinkLimit.tryUse()) return@withContext Reply(null, 0, false, true)
        val words = Prefs.length != "short"
        val full = Prefs.length == "full"
        val line = steps(fen, best.pvUci, if (full) 8 else maxOf(Prefs.arrows, 3))
        if (line.isEmpty()) return@withContext null
        val moverWhite = line.first().white

        val arrows = ArrayList<BoardArrow>()
        sorted.drop(1).take(2).forEach { l ->
            steps(fen, l.pvUci, 1).firstOrNull()?.let { s -> if (s.from != line.first().from || s.to != line.first().to) arrows += BoardArrow(s.from, s.to, CYAN_SOFT) }
        }
        line.take(Prefs.arrows).withIndex().reversed().forEach { (i, s) ->
            arrows += BoardArrow(s.from, s.to, if (s.white == moverWhite) CYAN else ORANGE, "${i + 1}")
        }
        val squares = LinkedHashMap<Square, Color>()
        line.take(Prefs.arrows).forEach { s -> if (s.captured != null) squares[s.to] = SQ_TAKE }
        if (squares[line.first().to] == null) squares[line.first().to] = SQ_MOVE

        val shown = line.take(if (full) 8 else Prefs.arrows)
        val mover = if (moverWhite) t("White") else t("Black")
        val sb = StringBuilder()
        opener(Prefs.tone, round).takeIf { it.isNotEmpty() }?.let { sb.append(it).append(' ') }
        sb.append(verdict(best)).append(' ')
        sb.append(t("{0} plays {1}", mover, say(shown.first(), words)))
        shown.drop(1).forEach { s -> sb.append(", ").append(t("then")).append(' ').append(say(s, words)) }
        sb.append('.')
        if (full) {
            val others = sorted.drop(1).take(2).mapNotNull { l -> steps(fen, l.pvUci, 1).firstOrNull()?.let { say(it, words) + " (" + l.scoreText + ")" } }
            if (others.isNotEmpty()) sb.append(' ').append(t("Other ideas: {0}.", others.joinToString(", ")))
        }
        val art = Art(arrows, squares, sb.toString().trim())
        synchronized(cache) { cache[key] = art }
        Reply(art, null, true, false)
    }

}
