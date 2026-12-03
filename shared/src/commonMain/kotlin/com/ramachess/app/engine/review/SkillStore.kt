package com.ramachess.app.engine.review

import android.content.Context
import com.ramachess.app.data.AppSettings
import com.ramachess.app.data.SessionManager
import org.json.JSONArray
import org.json.JSONObject
import jcompat.lang.System
import jcompat.lang.synchronized
import jcompat.lang.Integer

/**
 * The lifetime skill tree, kept on this phone per account (there is no per-user stats sync on the
 * server to ride on, so it stays local). Each reviewed game adds its points once: the game's key is
 * remembered with what it added, so opening the same review again shows the same "Skills +N" and
 * adds nothing.
 */
object SkillStore {
    private const val PREFS = "ramachess_review_skills"
    private const val MAX_GAMES = 400

    data class GameResult(val points: Int, val gains: Map<String, Int>, val gainedNow: Set<String>)

    private fun prefs() = AppSettings.context()?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun key() = "tree_" + (SessionManager.userId ?: "local")

    private fun read(): JSONObject = runCatching { JSONObject(prefs()?.getString(key(), null) ?: "{}") }.getOrElse { JSONObject() }

    fun progress(): Map<String, Int> {
        val p = read().optJSONObject("p") ?: return emptyMap()
        return p.keys().asSequence().associateWith { p.optInt(it) }
    }

    /** A stable key of one game: start position, moves and players. */
    fun gameKey(g: ReviewGame): String =
        Integer.toHexString((g.fens.firstOrNull().orEmpty() + "|" + g.ucis.joinToString(" ") + "|" + g.white + "|" + g.black).hashCode())

    /** Adds the game once and returns its points; a game already added returns what it added then. */
    fun addGame(key: String, gains: Map<String, Int>): GameResult { synchronized(this) {   // iOS port: was @Synchronized (JVM only); the same lock, taken by hand
        val root = read()
        val games = root.optJSONObject("g") ?: JSONObject()
        games.optJSONObject(key)?.let { saved ->
            val gs = saved.optJSONObject("s")
            val m = gs?.keys()?.asSequence()?.associateWith { gs.optInt(it) } ?: emptyMap()
            val now = saved.optJSONArray("n")?.let { a -> List(a.length()) { a.optString(it) }.toSet() } ?: emptySet()
            return GameResult(saved.optInt("pts"), m, now)
        }
        val old = progress()
        val (merged, pts) = Skills.merge(old, gains)
        val gainedNow = merged.filter { (id, v) -> v > (old[id] ?: 0) }.keys
        val p = JSONObject(); merged.forEach { (k, v) -> p.put(k, v) }
        val s = JSONObject(); gains.forEach { (k, v) -> s.put(k, v) }
        games.put(key, JSONObject().put("pts", pts).put("s", s).put("n", JSONArray(gainedNow.toList())).put("t", System.currentTimeMillis()))
        // keep the newest games only
        if (games.length() > MAX_GAMES) {
            val ks = games.keys().asSequence().toList().sortedBy { games.optJSONObject(it)?.optLong("t") ?: 0L }
            ks.take(games.length() - MAX_GAMES).forEach { games.remove(it) }
        }
        root.put("p", p).put("g", games)
        prefs()?.edit()?.putString(key(), root.toString())?.apply()
        return GameResult(pts, gains, gainedNow)
    } }
}
