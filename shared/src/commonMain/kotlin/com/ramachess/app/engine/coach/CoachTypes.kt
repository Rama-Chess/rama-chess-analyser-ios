package com.ramachess.app.engine.coach

import kotlin.math.abs

/**
 * An engine score, always from WHITE's point of view (the way Stockfish lines are stored).
 * [cp] = centipawns (100 = one pawn), [mate] = mate in N moves (positive = White mates, negative = Black
 * mates). One of the two is normally set; when both are null the score is unknown.
 */
data class Eval(val cp: Int?, val mate: Int?) {
    /** The same score seen from the solver's side: positive = good for the solver. Mate is +/-100000. */
    fun forSide(white: Boolean): Int {
        val s = when {
            mate != null && mate != 0 -> if (mate > 0) 100000 - mate else -100000 - mate
            cp != null -> cp
            else -> 0
        }
        return if (white) s else -s
    }

    /** Mate-in-N for the solver (N > 0), against the solver (N < 0), or null. */
    fun mateFor(white: Boolean): Int? = mate?.let { if (white) it else -it }

    val known: Boolean get() = cp != null || mate != null
}

/** What the solver has to achieve in this position. */
enum class Goal { WIN, DRAW, MATE }

/** Where in the app the coach is speaking. Changes the openers and the advice, never the facts. */
enum class CoachMode { PUZZLE, TRAINING_GM, OPENING, ENDGAME, STUDY }

/**
 * The coach's situation: which screen, the goal, and an optional topic — the opening name
 * ("Sicilian Defence"), the endgame chapter ("Rook endings"), the GM game ("Tal vs Larsen, 1965")
 * or the study's title. The topic is said once in the intro.
 */
data class CoachContext(
    val mode: CoachMode = CoachMode.PUZZLE,
    val topic: String? = null,
    val goal: Goal = Goal.WIN,
)

// ── small shared helpers ─────────────────────────────────────────────────────────────────

internal object CoachText {
    private val NAMES = mapOf('p' to "pawn", 'n' to "knight", 'b' to "bishop", 'r' to "rook", 'q' to "queen", 'k' to "king")
    private val NUMBERS = listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
        "eleven", "twelve")

    fun pieceName(c: Char?): String = NAMES[c?.lowercaseChar()] ?: "piece"
    fun plural(c: Char?): String = when (c?.lowercaseChar()) { 'b' -> "bishops"; 'n' -> "knights"; 'r' -> "rooks"; 'q' -> "queens"; 'p' -> "pawns"; else -> "pieces" }
    fun num(n: Int): String = if (n in NUMBERS.indices) NUMBERS[n] else n.toString()
    fun sideName(white: Boolean) = if (white) "White" else "Black"

    /** djb2, made non-negative. Same input, same number — so the same puzzle always reads the same. */
    fun hash(s: String): Int {
        var h = 5381
        for (c in s) h = (h shl 5) + h + c.code
        return h and 0x7fffffff
    }

    /** Pick one entry of [list] for [seed]; [salt] keeps two picks with the same seed apart. */
    fun <T> pick(list: List<T>, seed: Int, salt: Int = 0): T {
        val x = (seed.toLong() * 31L + salt.toLong() * 7919L + 17L)
        return list[(abs(x) % list.size).toInt()]
    }

    /** Fill {name} slots, then make the first letter a capital. */
    fun fill(template: String, vars: Map<String, String>): String {
        var s = template
        for ((k, v) in vars) s = s.replace("{$k}", v)
        return capFirst(s)
    }

    /** Capital first letter — but never on a pawn move like "exf2" or "a6" that starts a sentence. */
    fun capFirst(s: String): String =
        if (s.isNotEmpty() && s[0].isLowerCase() && !Regex("^[a-h][1-8x]").containsMatchIn(s)) s[0].uppercaseChar() + s.substring(1) else s

    /** "one step", "two steps". */
    fun count(n: Int, word: String) = "${num(n)} $word${if (n == 1) "" else "s"}"

    /** The number slots a phrase may use: {n}, {steps}, {moves}, {squares}, {secs}. */
    fun counts(n: Int): Map<String, String> = mapOf(
        "n" to num(n), "steps" to count(n, "step"), "moves" to count(n, "move"),
        "squares" to count(n, "square"), "secs" to count(n, "second"),
    )

    /**
     * A move as it may appear in a sentence: plain SAN without annotation marks, and the promotion
     * sign spelled without "=" ("e8=Q" -> "e8Q") — the owner wants no raw symbols in coach text.
     */
    fun say(san: String): String = SanWords.words(san)   // full words, never piece letters (owner, oct21)

    /** "a, b and c". */
    fun list(items: List<String>): String = when (items.size) {
        0 -> ""
        1 -> items[0]
        else -> items.dropLast(1).joinToString(", ") + " and " + items.last()
    }

    /** Remove anything that is notation-symbol rather than English, as a last safety net. */
    fun clean(s: String): String = s
        .replace("+−", "").replace("−+", "").replace("+-", "").replace("-+", "")
        .replace("±", "").replace("∓", "").replace("⩲", "").replace("⩱", "")
        .replace("?!", "").replace("!?", "").replace("=", "")
        .replace(Regex(" {2,}"), " ")
        .replace(" .", ".").replace(" ,", ",")
        .trim()
}
