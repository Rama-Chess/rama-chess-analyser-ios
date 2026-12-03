package com.ramachess.app.engine.review

import com.ramachess.app.engine.MoveQuality
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.concurrent.Volatile

/**
 * Estimated game rating, read from assets/review/elo_fit.json - fitted from real rated Lichess games
 * (tools/elo-fit, owner nov03: "don't make guess work").
 *
 * Version 2 (owner nov03: "with how many blunders, mistakes, brilliant moves, best moves and all the others"):
 * a linear model per time-control class (blitz / rapid / classical, "all" when the class is not known) on the
 * RATE of each move class (count / own moves), accuracy, accuracy^2, ACPL and the number of moves; a second
 * model also uses the opponent's rating when the app knows it (much better: MAE ~125 vs ~175).
 * The old v1 "points" curve (accuracy only) is kept as the fallback.
 *
 * The move classes for the model are counted the way the training data could count them (Lichess evals only,
 * see [featureClass]): book / brilliant / missed win from our grades, everything else by the lost winning chance.
 */
object EloFit {
    @Volatile var points: List<Pair<Double, Double>> = emptyList(); private set
    @Volatile var fitted: Boolean = false; private set
    @Volatile private var models: Map<String, Map<String, Model>> = emptyMap()
    @Volatile private var clampLo = 600.0
    @Volatile private var clampHi = 2800.0
    @Volatile private var tried = false

    /** One linear model: rating = intercept + sum(coef[i] * feature[names[i]]). [mae] = its held-out error. */
    class Model(val names: List<String>, val intercept: Double, val coef: List<Double>, val mae: Int)

    /** What the model looks at, for one side of one game. Rates are count / own moves (0..1). */
    data class Features(
        val book: Double = 0.0, val best: Double = 0.0, val excellent: Double = 0.0, val inaccuracy: Double = 0.0,
        val mistake: Double = 0.0, val blunder: Double = 0.0, val miss: Double = 0.0, val brilliant: Double = 0.0,
        val accuracy: Double, val acpl: Double, val moves: Int,
        val timeClass: String? = null,      // "blitz" / "rapid" / "classical", null = not known
        val opponent: Int? = null,          // opponent's rating when known
    ) {
        fun value(name: String): Double? = when (name) {
            "book" -> book; "best" -> best; "excellent" -> excellent; "inaccuracy" -> inaccuracy
            "mistake" -> mistake; "blunder" -> blunder; "miss" -> miss; "brilliant" -> brilliant
            "accuracy" -> accuracy; "accuracy2" -> accuracy * accuracy / 100.0
            "acpl" -> min(acpl, 300.0); "moves10" -> min(moves, 100) / 10.0
            "opponent" -> opponent?.toDouble()
            else -> null
        }
    }

    /** [estimate] = true when the opponent's rating was not known (the weaker model). */
    data class Estimate(val rating: Int, val margin: Int, val estimate: Boolean)

    fun parse(json: String) {
        val o = JSONObject(json)
        val arr = o.optJSONArray("points")
        val pts = ArrayList<Pair<Double, Double>>()
        if (arr != null) for (i in 0 until arr.length()) {
            val p = arr.optJSONArray(i) ?: continue
            pts.add(p.optDouble(0) to p.optDouble(1))
        }
        points = pts.sortedBy { it.first }
        fitted = o.optBoolean("fitted", false)
        val m2 = o.optJSONObject("model2")
        val out = HashMap<String, Map<String, Model>>()
        if (m2 != null) {
            m2.optJSONArray("clamp")?.let { clampLo = it.optDouble(0, 600.0); clampHi = it.optDouble(1, 2800.0) }
            fun names(k: String) = m2.optJSONArray(k)?.let { a -> List(a.length()) { a.optString(it) } } ?: emptyList()
            val featNames = mapOf("noOpp" to names("features"), "withOpp" to names("featuresOpp"))
            val cls = m2.optJSONObject("classes")
            cls?.keys()?.forEach { c ->
                val co = cls.optJSONObject(c) ?: return@forEach
                val per = HashMap<String, Model>()
                for ((kind, nm) in featNames) {
                    val mo = co.optJSONObject(kind) ?: continue
                    val cf = mo.optJSONArray("coef") ?: continue
                    if (cf.length() != nm.size) continue
                    per[kind] = Model(nm, mo.optDouble("intercept"), List(cf.length()) { cf.optDouble(it) }, mo.optDouble("mae", 0.0).roundToInt())
                }
                if (per.isNotEmpty()) out[c] = per
            }
        }
        models = out
        tried = true
    }

    private fun ensure() {
        if (tried) return
        tried = true
        runCatching {
            val ctx = com.ramachess.app.data.AppSettings.context() ?: return
            ctx.assets.open("review/elo_fit.json").bufferedReader().use { parse(it.readText()) }
        }
    }

    /** v1: the rating for an accuracy 0..100 from the accuracy-only curve, or 0 when no curve is loaded. */
    fun rating(accuracy: Double): Int {
        ensure()
        val pts = points
        if (pts.size < 2) return 0
        val a = accuracy.coerceIn(pts.first().first, pts.last().first)
        for (i in 1 until pts.size) {
            val (x0, y0) = pts[i - 1]; val (x1, y1) = pts[i]
            if (a <= x1) return if (x1 == x0) y1.roundToInt() else (y0 + (y1 - y0) * (a - x0) / (x1 - x0)).roundToInt()
        }
        return pts.last().second.roundToInt()
    }

    /** v2: the model for this time class (else "all"), with the opponent's rating when known. Null = no v2 model. */
    fun estimate(f: Features): Estimate? {
        ensure()
        val per = models[f.timeClass ?: "all"] ?: models["all"] ?: return null
        val withOpp = f.opponent != null && f.opponent > 0
        val m = (if (withOpp) per["withOpp"] else null) ?: per["noOpp"] ?: return null
        var y = m.intercept
        for (i in m.names.indices) y += m.coef[i] * (f.value(m.names[i]) ?: return null)
        return Estimate(y.coerceIn(clampLo, clampHi).roundToInt(), m.mae, estimate = m.names.none { it == "opponent" })
    }

    /** The model's move class of one graded move (the training data's rules - eval-only, see tools/elo-fit/extract2.py). */
    fun featureClass(m: ReviewedMove, forced: Boolean): String = when {
        m.quality == MoveQuality.BOOK -> "book"
        forced -> "best"                          // mate, or the only legal move
        m.quality == MoveQuality.BRILLIANT -> "brilliant"
        m.quality == MoveQuality.MISSED_WIN -> "miss"
        m.loss <= 0.005 -> "best"
        m.loss <= 0.02 -> "excellent"
        m.loss <= 0.05 -> "good"
        m.loss <= 0.10 -> "inaccuracy"
        m.loss <= 0.20 -> "mistake"
        else -> "blunder"
    }

    /** The features of one side from the graded moves. [forced] tells if move i (index into [moves]) was forced. */
    fun featuresOf(
        moves: List<ReviewedMove>, white: Boolean, accuracy: Double, standardStart: Boolean,
        timeClass: String?, opponent: Int?, forced: (Int) -> Boolean = { moves[it].san.endsWith("#") },
    ): Features {
        val mine = moves.indices.filter { moves[it].white == white }
        val n = max(1, mine.size).toDouble()
        val c = HashMap<String, Int>()
        var lossSum = 0.0
        for (i in mine) {
            val k = featureClass(moves[i], forced(i)); c[k] = (c[k] ?: 0) + 1
            // ACPL like lila: cp ceiled to +-1000, a mate = +-1000, the start position = +15
            val m = moves[i]
            val b = if (m.ply == 1 && standardStart) 15.0 else ReviewGrader.lilaCp(m.before)
            val a = ReviewGrader.lilaCp(m.after)
            lossSum += max(0.0, if (white) b - a else a - b)
        }
        fun r(k: String) = (c[k] ?: 0) / n
        return Features(r("book"), r("best"), r("excellent"), r("inaccuracy"), r("mistake"), r("blunder"), r("miss"), r("brilliant"),
            accuracy, if (mine.isEmpty()) 0.0 else lossSum / mine.size, mine.size, timeClass, opponent)
    }

    /** Lichess speed from a PGN TimeControl "base+inc" (seconds): base + 40 * inc. Null when unknown / bullet. */
    fun timeClass(tc: String?): String? {
        val p = tc?.trim()?.split("+") ?: return null
        val base = p.getOrNull(0)?.toIntOrNull() ?: return null
        val inc = p.getOrNull(1)?.toIntOrNull() ?: 0
        val t = base + 40 * inc
        return when { t < 179 -> null; t < 479 -> "blitz"; t < 1499 -> "rapid"; else -> "classical" }
    }

    // ── v3 (owner nov05, "Plan B"): the accuracy table + the opponent's rating ─────────────────────────────────

    /** Lowest / highest game rating ever shown, and how far above the opponent's rating it may go. */
    const val MIN_RATING = 600
    const val MAX_RATING = 2882
    const val OPP_CAP = 300

    /**
     * Accuracy -> Elo, straight lines between the points. 92-100 fixed by the owner (92-95 = 2600-2700, 95-98 =
     * 2700-2820, 98-100 = 2820-2882); below 92 the median accuracy of each real-Elo band (Lichess games for
     * 1000-1999, FIDE games for 2000-2599; 4642 player-games, elo-check nov05), joining 2600 at 92. Below 45 = 400.
     */
    val TABLE: List<Pair<Double, Double>> = listOf(
        // owner nov05 (to try himself): 60% = 1400, 70% = 1500, then a steady +50 per 1% up to 92% = 2600;
        // below 60% down gently to 600. Earlier fitted table (real-player curve) in git history (b9271a7).
        30.0 to 600.0, 40.0 to 900.0, 50.0 to 1150.0, 60.0 to 1400.0, 70.0 to 1500.0, 80.0 to 2000.0, 85.0 to 2250.0,
        90.0 to 2500.0, 92.0 to 2600.0,
        95.0 to 2700.0, 98.0 to 2820.0, 100.0 to 2882.0,
    )

    /** The table's Elo for an accuracy 0..100 (not rounded). */
    fun tableRating(accuracy: Double): Double {
        val a = accuracy.coerceIn(TABLE.first().first, TABLE.last().first)
        for (i in 1 until TABLE.size) {
            val (x0, y0) = TABLE[i - 1]; val (x1, y1) = TABLE[i]
            if (a <= x1) return y0 + (y1 - y0) * (a - x0) / (x1 - x0)
        }
        return TABLE.last().second
    }

    /** Margins shown with the number: the elo-check nov05 average errors (opponent known ~140-220). */
    const val MARGIN_WITH_OPP = 170

    /**
     * The game rating of one side (owner nov05). [opponent] = the BOT's level in a game against one of the app's
     * bots, else null (online games and imported PGNs never pass it - accounts and tags can be anything):
     *  - null -> the table only ("rough estimate");
     *  - a bot -> below 88% today's opponent model [withOpp] (the v2 "withOpp" estimate), 88-92% a smooth blend into
     *    the table, 92% and up the table; then never more than opponent + [OPP_CAP].
     * Always [MIN_RATING]..[MAX_RATING].
     */
    fun rate(accuracy: Double, opponent: Int?, withOpp: Int?): Estimate {
        var r = tableRating(accuracy)
        val opp = opponent?.takeIf { it > 0 }
        // owner nov05 (after "You 75% = 2690" vs Stockfish): the old opponent model pushed weak games up just because the
        // bot was strong. A bot game now = the accuracy table, only capped at bot level + OPP_CAP.
        if (opp != null) r = min(r, (opp + OPP_CAP).toDouble())
        val v = r.roundToInt().coerceIn(MIN_RATING, MAX_RATING)
        return if (opp != null) Estimate(v, MARGIN_WITH_OPP, estimate = false) else Estimate(v, 0, estimate = true)
    }

    fun label(): String = if (fitted) "Game rating" else "Game rating (beta)"

    /** "Game rating (±130)" or "Game rating (estimate, ±180)" for the two sides of a report. */
    fun label(r: GameReport): String {
        val margin = max(r.white.ratingMargin, r.black.ratingMargin)
        if (margin <= 0) return label()
        val est = r.white.ratingEstimate || r.black.ratingEstimate
        return if (est) "Game rating (estimate, ±$margin)" else "Game rating (±$margin)"
    }

    /** "≈1450" or "–". */
    fun text(s: SideReport): String = if (s.rating > 0) "≈${s.rating}" else "–"
}
