package com.ramachess.app.engine.review

import jcompat.net.URLEncoder

/** The reviewed game as PGN text and as a link that opens it on the website's analysis board. */
object ReviewPgn {
    private const val START = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

    fun of(g: ReviewGame): String {
        val sb = StringBuilder()
        fun tag(k: String, v: String) = sb.append("[").append(k).append(" \"").append(v.replace("\"", "'")).append("\"]\n")
        tag("Event", "Rama Chess Game Review")
        tag("White", g.white); tag("Black", g.black); tag("Result", g.result)
        val start = g.fens.firstOrNull().orEmpty()
        val custom = start.isNotBlank() && start.split(" ").take(4) != START.split(" ").take(4)
        if (custom) { tag("SetUp", "1"); tag("FEN", start) }
        g.opening?.let { tag("Opening", it) }
        sb.append("\n")
        val blackFirst = start.split(" ").getOrNull(1) == "b"
        var num = start.split(" ").getOrNull(5)?.toIntOrNull() ?: 1
        val parts = ArrayList<String>()
        g.sans.forEachIndexed { i, san ->
            val whiteMove = (i % 2 == 0) != blackFirst
            if (whiteMove) parts.add("$num. $san")
            else { parts.add(if (i == 0) "$num... $san" else san); num++ }
        }
        sb.append(parts.joinToString(" ")).append(" ").append(g.result)
        return sb.toString().trim()
    }

    /** The website's analysis board reads a PGN from the part after '#'. */
    fun webLink(g: ReviewGame): String =
        "https://ramachess.com/analyser.html#" + URLEncoder.encode(of(g), "UTF-8").replace("+", "%20")
}
