package com.ramachess.app.ui.components

import androidx.compose.ui.graphics.Color
import com.ramachess.app.engine.ChessGame
import com.ramachess.app.engine.PieceColor
import com.ramachess.app.engine.Square
import com.ramachess.app.engine.StockfishEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.toRequestBody
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import jcompat.coroutines.IO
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

    /** Looks left today as the server last said (null = not known yet / Premium). */
    var lastLeft by androidx.compose.runtime.mutableStateOf<Int?>(null)

    private val http by lazy {
        okhttp3.OkHttpClient.Builder()
            .certificatePinner(com.ramachess.app.data.remote.NetSecurity.pinner)
            .addInterceptor(com.ramachess.app.data.remote.AuthInterceptor)
            .callTimeout(8, jcompat.util.concurrent.TimeUnit.SECONDS)
            .build()
    }

    // The same line asked twice (moving back and forth) is answered from here.
    private val cache = object : LinkedHashMap<String, Art>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Art>) = size > 60
    }

    private fun findKing(g: ChessGame, c: PieceColor): Square? {
        for (r in 0..7) for (f in 0..7) { val p = g.getPiece(Square(f, r)); if (p != null && p.color == c && p.type.lowercaseChar() == 'k') return Square(f, r) }
        return null
    }

    /** The moves of [pv] from [fen] as plain facts, with an id per piece so a piece moving twice is known. */
    private fun facts(fen: String, pv: List<String>, max: Int): JSONArray {
        val out = JSONArray()
        try {
            val g = ChessGame().apply { loadFen(fen) }
            val ids = HashMap<Square, Int>()
            var next = 0
            for (u in pv.take(max)) {
                if (u.length < 4) break
                val f = Square.fromAlgebraic(u.substring(0, 2)) ?: break
                val to = Square.fromAlgebraic(u.substring(2, 4)) ?: break
                val white = g.turn == PieceColor.WHITE
                val id = ids.remove(f) ?: next++
                if (!g.makeMove(f, to, u.getOrNull(4))) break
                ids.remove(to); ids[to] = id
                val m = g.moveHistory.last()
                if (m.isCastle) {
                    val r = f.rank
                    if (to.file == 6) { ids.remove(Square(7, r)); ids[Square(5, r)] = next++ } else { ids.remove(Square(0, r)); ids[Square(3, r)] = next++ }
                }
                val king = if (m.isCheck) findKing(g, if (white) PieceColor.BLACK else PieceColor.WHITE) else null
                out.put(JSONObject().put("san", m.san).put("f", f.algebraic).put("t", to.algebraic).put("p", m.piece.lowercaseChar().toString())
                    .put("c", m.captured?.lowercaseChar()?.toString() ?: JSONObject.NULL).put("k", m.isCheck).put("m", m.san.endsWith("#"))
                    .put("w", white).put("id", id).put("ks", king?.algebraic ?: JSONObject.NULL))
            }
        } catch (_: Throwable) {}
        return out
    }

    private fun color(hex: String?): Color? = try { hex?.let { Color(it.toLong(16).toInt()) } } catch (_: Throwable) { null }

    /** Asks the server for the picture and words of these lines. Null = no answer (offline, error). */
    suspend fun fetch(fen: String, lines: List<StockfishEngine.EngineLine>, round: Int, device: String): Reply? = withContext(Dispatchers.IO) {
        val body = JSONObject().put("round", round).put("arrows", Prefs.arrows).put("length", Prefs.length).put("tone", Prefs.tone)
            .put("lines", JSONArray().apply {
            lines.sortedBy { it.multipv }.take(5).forEach { l ->
                put(JSONObject().put("mpv", l.multipv).put("cp", l.cpWhite ?: JSONObject.NULL).put("mate", l.mateWhite ?: JSONObject.NULL)
                    .put("plies", facts(fen, l.pvUci, if (l.multipv == 1) 8 else 1)))
            }
        }).toString()
        synchronized(cache) { cache[body] }?.let { return@withContext Reply(it, lastLeft, lastLeft == null, false) }
        try {
            val b = okhttp3.Request.Builder().url(API)
            if (device.isNotEmpty()) b.header("X-RC-Device", device)
            val req = b.post(body.toRequestBody("application/json".toMediaTypeOrNull())).build()
            http.newCall(req).execute().use { r ->
                val txt = r.body?.string() ?: return@use null
                val j = JSONObject(txt)
                if (!j.optBoolean("ok")) {
                    return@use if (j.optString("error") == "limit") Reply(null, 0, false, true).also { lastLeft = 0 } else null
                }
                val premium = j.optBoolean("premium")
                val left = if (j.isNull("left")) null else j.optInt("left")
                lastLeft = if (premium) null else left
                val arrows = ArrayList<BoardArrow>()
                j.optJSONArray("arrows")?.let { a ->
                    for (i in 0 until a.length()) {
                        val o = a.optJSONObject(i) ?: continue
                        val f = Square.fromAlgebraic(o.optString("f")) ?: continue
                        val t = Square.fromAlgebraic(o.optString("t")) ?: continue
                        val c = color(o.optString("c")) ?: continue
                        arrows += BoardArrow(f, t, c, if (o.isNull("l")) null else o.optString("l"))
                    }
                }
                val squares = LinkedHashMap<Square, Color>()
                j.optJSONArray("squares")?.let { a ->
                    for (i in 0 until a.length()) {
                        val o = a.optJSONObject(i) ?: continue
                        val s = Square.fromAlgebraic(o.optString("s")) ?: continue
                        squares[s] = color(o.optString("c")) ?: continue
                    }
                }
                val art = Art(arrows, squares, j.optString("text"))
                synchronized(cache) { cache[body] = art }
                Reply(art, left, premium, false)
            }
        } catch (_: Throwable) { null }
    }

}
