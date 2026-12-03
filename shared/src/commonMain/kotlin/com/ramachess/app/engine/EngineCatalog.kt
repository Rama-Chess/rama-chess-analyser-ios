package com.ramachess.app.engine

import com.ramachess.app.data.content.AppConfig
import org.json.JSONObject

/**
 * Engines from the server (api/content section `engines`, owner oct22). [EngineStore] keeps the built-in list
 * (each engine's PROGRAM is inside the APK) and lays the server's words on top:
 *
 *   engines   {"<id>": {name, about, author, elo, female, image, profileUrl, gamesUrl,
 *                       netFile, netUrl, netBytes, netSha256}}   any field left out keeps the APK's value
 *   order     ["sf19lite", "sf19", ...]   the order of the Engines page / pickers (missing ids keep theirs, after)
 *   free      ["sf19", "rodent", ...]     engines free for everyone (Analyser + Play Bots)
 *
 * A NEW engine needs an app update (its program must be inside the APK - Google Play does not allow
 * downloading programs). A new BRAIN (NNUE file) for an engine that already downloads one is data only:
 * give netFile + netUrl + netBytes + netSha256 together; phones download it the next time it is opened.
 */
object EngineCatalog {
    private val SHA = Regex("[0-9a-f]{12,64}")
    private val FILE = Regex("[A-Za-z0-9._\\-]{3,80}")

    private fun https(o: JSONObject, k: String): String? = o.optString(k).takeIf { it.startsWith("https://") && it.length < 300 }

    /** The built-in list with the server's changes and order. */
    fun apply(builtin: List<EngineSpec>): List<EngineSpec> {
        val j = AppConfig.section("engines") ?: return builtin
        val over = j.optJSONObject("engines")
        val list = builtin.map { b ->
            val o = over?.optJSONObject(b.id) ?: return@map b
            var s = b.copy(
                name = o.optString("name").takeIf { it.isNotBlank() && it.length <= 40 } ?: b.name,
                about = o.optString("about").takeIf { it.isNotBlank() && it.length <= 300 } ?: b.about,
                author = o.optString("author").takeIf { it.isNotBlank() && it.length <= 120 } ?: b.author,
                elo = o.optInt("elo", b.elo).takeIf { it in 1000..4000 } ?: b.elo,
                female = if (o.has("female")) o.optBoolean("female", b.female) else b.female,
                imageOverride = https(o, "image") ?: b.imageOverride,
                profileOverride = https(o, "profileUrl") ?: b.profileOverride,
                gamesOverride = https(o, "gamesUrl") ?: b.gamesOverride,
            )
            // a new brain: only for an engine that already downloads one, and only all four together
            val nf = o.optString("netFile"); val nu = https(o, "netUrl"); val nb = o.optLong("netBytes", 0); val ns = o.optString("netSha256")
            if (b.netFile != null && FILE.matches(nf) && nu != null && nb in 1_000L..400_000_000L && SHA.matches(ns))
                s = s.copy(netFile = nf, netUrl = nu, netBytes = nb, netSha256 = ns)
            s
        }
        val order = j.optJSONArray("order")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: return list
        val rank = order.withIndex().associate { it.value to it.index }
        return list.withIndex().sortedWith(compareBy({ rank[it.value.id] ?: (order.size + it.index) }, { it.index })).map { it.value }
    }

    /** Engines free for everyone, or null = the APK's list. */
    fun free(): Set<String>? = AppConfig.arr("engines", "free")?.let { a -> (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() }.toSet() }
}
