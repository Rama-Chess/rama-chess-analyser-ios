package com.ramachess.app.ui.screens.study

import com.ramachess.app.engine.Square
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import jcompat.coroutines.IO
import jcompat.lang.synchronized
import jcompat.util.LinkedHashMap

/**
 * Study + Opening Explorer data (owner, oct22): everything comes from ramachess.com when the screen
 * opens - nothing sits in the APK. Locks are decided by the server (402 = Premium game).
 */
object StudyApi {
    private const val BASE = "https://ramachess.com/api/"
    private val http by lazy {
        okhttp3.OkHttpClient.Builder()
            .certificatePinner(com.ramachess.app.data.remote.NetSecurity.pinner)
            .addInterceptor(com.ramachess.app.data.remote.AuthInterceptor)
            .callTimeout(20, jcompat.util.concurrent.TimeUnit.SECONDS)
            .build()
    }

    /** 402: a Premium game. [suggest] = the plan that opens it ("pro" | "max"), [serverMessage] = the server's line (plans oct22). */
    class Locked(val suggest: String = "max", val serverMessage: String? = null) : Exception("premium")

    private suspend fun get(url: String): JSONObject = withContext(Dispatchers.IO) {
        http.newCall(okhttp3.Request.Builder().url(url).build()).execute().use { r ->
            val body = r.body?.string() ?: ""
            if (r.code == 402) {
                val j = runCatching { JSONObject(body) }.getOrNull()
                throw Locked(j?.optString("suggest")?.ifEmpty { null } ?: "max", j?.optString("message")?.ifEmpty { null })
            }
            if (!r.isSuccessful) throw jcompat.io.IOException("HTTP ${r.code}")
            JSONObject(body)
        }
    }

    private fun enc(s: String) = jcompat.net.URLEncoder.encode(s, "UTF-8")
    private fun JSONObject.str(k: String): String? = if (isNull(k) || !has(k)) null else optString(k).takeIf { it.isNotBlank() }

    // ───────────── Opening Explorer ─────────────
    data class ExMove(val uci: String, val san: String, val white: Long, val draws: Long, val black: Long, val avg: Int) {
        val total get() = white + draws + black
    }
    data class ExGame(val id: String, val source: String, val white: String, val black: String, val result: String, val year: String)
    data class Explorer(val white: Long, val draws: Long, val black: Long, val moves: List<ExMove>, val games: List<ExGame>, val eco: String?, val name: String?) {
        val total get() = white + draws + black
    }

    private val exCache = object : LinkedHashMap<String, Explorer>(64, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Explorer>) = size > 120
    }

    suspend fun explorer(fen: String, db: String): Explorer {
        val key = "$db|$fen"
        synchronized(exCache) { exCache[key] }?.let { return it }
        val j = get("${BASE}explorer.php?db=$db&fen=${enc(fen)}")
        val moves = j.optJSONArray("moves") ?: JSONArray()
        val games = j.optJSONArray("topGames") ?: JSONArray()
        val op = j.optJSONObject("opening")
        val ex = Explorer(
            j.optLong("white"), j.optLong("draws"), j.optLong("black"),
            (0 until moves.length()).mapNotNull { moves.optJSONObject(it) }.map {
                ExMove(it.optString("uci"), it.optString("san"), it.optLong("white"), it.optLong("draws"), it.optLong("black"), it.optInt("averageRating"))
            },
            (0 until games.length()).mapNotNull { games.optJSONObject(it) }.map {
                ExGame(it.optString("id"), it.optString("source"), it.optString("white"), it.optString("black"), it.optString("result"), it.optString("year"))
            },
            op?.str("eco"), op?.str("name"),
        )
        synchronized(exCache) { exCache[key] = ex }
        return ex
    }

    /** A top game of the explorer as a plain PGN (it opens in the Analyser - owner, oct22). */
}
