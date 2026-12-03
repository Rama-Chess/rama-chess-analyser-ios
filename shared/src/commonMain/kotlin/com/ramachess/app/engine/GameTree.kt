package com.ramachess.app.engine

import org.json.JSONArray
import org.json.JSONObject
import jcompat.lang.format

const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

/** Default Event shown in Game Details / written to PGN when no game-specific event is set. */
const val DEFAULT_EVENT = "Rama Chess Game"
/** Branding written ONLY into exported PGN (never stored in headers, never shown in Game Details). */
const val PGN_SITE = "https://ramachess.com"
const val PGN_APP = "RamaChess App"

/** Today's date in PGN format (yyyy.MM.dd). */
private fun today(): String =
    jcompat.text.SimpleDateFormat("yyyy.MM.dd", jcompat.util.Locale.US).format(jcompat.util.Date())

/** A serializable annotation arrow on a board position. */
data class SerArrow(val from: Int, val to: Int, val color: Long)

/**
 * One node in the analysis tree. children[0] is the mainline continuation; children[1..] are
 * sub-variations (each of which can itself have children[0] mainline + further sub-variations).
 */
class MoveNode(
    val id: Int,
    val parent: MoveNode?,
    val ply: Int,
    var fen: String,
    var san: String = "",
    var fromSq: Square? = null,
    var toSq: Square? = null,
    var color: PieceColor? = null,
    var promotion: Char? = null
) {
    val children = mutableListOf<MoveNode>()
    var evalWhite: Double? = null
    var bestUci: String? = null
    var secondUci: String? = null
    var quality: MoveQuality? = null
    var comment: String = ""
    val arrows = mutableListOf<SerArrow>()
    val fills = HashMap<Int, Long>() // square index -> ARGB

    val isWhiteMove: Boolean get() = color == PieceColor.WHITE
    val moveNumber: Int get() = (ply + 1) / 2
    val isRoot: Boolean get() = parent == null
}

class GameTree {
    var root = MoveNode(0, null, 0, START_FEN)
        private set
    var current = root
    private var nextId = 1
    val headers = linkedMapOf(
        "Event" to DEFAULT_EVENT, "White" to "White", "Black" to "Black", "Result" to "*", "Date" to today()
    )

    /** Restores the default game details (used by New Game and whenever a fresh tree is started). */
    private fun resetHeaders() {
        headers.clear()
        headers["Event"] = DEFAULT_EVENT
        headers["White"] = "White"
        headers["Black"] = "Black"
        headers["Result"] = "*"
        headers["Date"] = today()
    }

    fun reset() {
        root = MoveNode(0, null, 0, START_FEN)
        current = root
        nextId = 1
        resetHeaders()
    }

    /** Makes [fen] the tree's starting position (used to load a FEN / set up a position). */
    fun loadFromFen(fen: String) {
        root = MoveNode(0, null, 0, fen)
        current = root
        nextId = 1
        resetHeaders()
    }

    /** Replaces this tree's contents with another tree's (used when loading a saved game). */
    fun adopt(other: GameTree) {
        root = other.root
        current = other.current
        nextId = other.nextId
        headers.clear(); headers.putAll(other.headers)
    }

    /** Plays a move from [current]; reuses an existing child or appends a new variation. Returns the node. */
    fun play(from: Square, to: Square, promo: Char?): MoveNode? {
        val g = ChessGame().apply { loadFen(current.fen) }
        if (!g.makeMove(from, to, promo)) return null
        val m = g.moveHistory.last()
        val moverWhite = current.fen.split(" ").getOrNull(1) != "b"
        // Reuse existing child with the same move (transposition within this line).
        current.children.firstOrNull { it.fromSq == from && it.toSq == to && it.promotion == promo }?.let {
            current = it; return it
        }
        val node = MoveNode(
            nextId++, current, current.ply + 1, g.getFen(), m.san, from, to,
            if (moverWhite) PieceColor.WHITE else PieceColor.BLACK, promo
        )
        current.children.add(node)
        current = node
        return node
    }

    fun back() { current.parent?.let { current = it } }
    fun next() { current.children.firstOrNull()?.let { current = it } }

    /** End of the current line: follow mainline children to the leaf. */
    fun lastOfLine() {
        var n = current
        while (n.children.isNotEmpty()) n = n.children[0]
        current = n
    }

    private fun isVariationFirstMove(n: MoveNode): Boolean {
        val p = n.parent ?: return false
        return p.children.indexOf(n) > 0 || p.parent == null
    }

    /**
     * Variation-aware "First move": jumps to the first move of the current variation; pressing again
     * climbs to the parent variation's first move, eventually reaching the game's first move / start.
     */
    fun firstOfVariation() {
        var n = current
        while (true) {
            val p = n.parent ?: break
            if (isVariationFirstMove(n)) break
            n = p
        }
        if (n === current) {
            val p = n.parent
            if (p != null) {
                var m: MoveNode = p
                while (true) {
                    val mp = m.parent ?: break
                    if (isVariationFirstMove(m)) break
                    m = mp
                }
                n = m
            }
        }
        current = n
    }

    /**
     * "First move" that respects the line you are actually in. Jumps to the first move of the
     * variation containing [current] — the INNERMOST one when variations are nested, so a move
     * inside an alternative's alternative lands on that inner branch's first move. On the main line
     * there is no enclosing variation, so it goes to the game start exactly as before.
     *
     * Pressing it again when already sitting on a variation's first move climbs OUT to the
     * enclosing variation's first move, and eventually to the start.
     */
    fun firstOfBranch() {
        val head = variationHead(current)
        current = if (head !== current) head else variationHead(current.parent ?: root)
    }

    /**
     * The first move of the variation [node] belongs to: climb up while [node] is the mainline (first)
     * child of its parent, stopping at the move that actually branches off (a non-first child). This
     * lets Promote / Make-Main work from ANY move inside a variation, not just the divergence point.
     */
    private fun variationHead(node: MoveNode): MoveNode {
        var n = node
        while (true) {
            val p = n.parent ?: return n
            if (p.children.indexOf(n) > 0) return n   // n is a variation's first move
            n = p
        }
    }

    /**
     * Promotes [node]'s line to the **true mainline all the way up to the root**. A move can sit
     * inside a variation that is itself inside another variation (any depth); making it the main
     * line means every ancestor variation it belongs to must also become the first child of its
     * parent. We therefore climb from [node] to the root, promoting each variation head to index 0
     * as we go — so no matter how deeply nested the branch is, one tap makes it the main game and
     * demotes the others to side variations automatically.
     */
    fun makeMainVariation(node: MoveNode) {
        var n: MoveNode = node
        while (true) {
            val head = variationHead(n)
            val p = head.parent ?: break   // reached the root's mainline — done
            p.children.remove(head)
            p.children.add(0, head)
            n = p                          // keep promoting the branch this line lives inside
        }
    }

    fun promoteVariation(node: MoveNode) {
        val head = variationHead(node)
        val p = head.parent ?: return
        val i = p.children.indexOf(head)
        if (i > 0) { p.children.removeAt(i); p.children.add(i - 1, head) }
    }

    fun delete(node: MoveNode) {
        val p = node.parent ?: return
        p.children.remove(node)
        current = p
    }

    // ── PGN import (full tree: mainline + variations + comments + annotations) ──

    /** Plays [san] from an arbitrary [node] (not necessarily `current`), returning the new node. */
    private fun playSanFrom(node: MoveNode, san: String): MoveNode? {
        current = node
        val g = ChessGame().apply { loadFen(node.fen) }
        if (!g.moveBySan(san)) return null
        val m = g.moveHistory.last()
        return play(m.from, m.to, m.promotion)
    }

    private fun nagToGlyph(nag: String): String? = when (nag) {
        "$1" -> "!"; "$2" -> "?"; "$3" -> "!!"; "$4" -> "??"; "$5" -> "!?"; "$6" -> "?!"; else -> null
    }

    /** Splits PGN movetext into moves, "(", ")", "{comment}" and "$nag" tokens (nesting-aware). */
    private fun tokenizePgn(text: String): List<String> {
        val out = ArrayList<String>()
        var i = 0
        val n = text.length
        while (i < n) {
            val c = text[i]
            when {
                c.isWhitespace() -> i++
                c == '{' -> {
                    val end = text.indexOf('}', i)
                    if (end < 0) { out.add(text.substring(i)); i = n }
                    else { out.add(text.substring(i, end + 1)); i = end + 1 }
                }
                c == ';' -> { val nl = text.indexOf('\n', i); i = if (nl < 0) n else nl + 1 }
                c == '(' -> { out.add("("); i++ }
                c == ')' -> { out.add(")"); i++ }
                else -> {
                    val sb = StringBuilder()
                    while (i < n && !text[i].isWhitespace() && text[i] != '(' && text[i] != ')' && text[i] != '{') {
                        sb.append(text[i]); i++
                    }
                    if (sb.isNotEmpty()) out.add(sb.toString())
                }
            }
        }
        return out
    }

    private fun colorArrow(c: Char): Long = when (c.uppercaseChar()) {
        'R' -> 0xCCFF3B30L; 'G' -> 0xCC34C759L; 'B' -> 0xCC007AFFL; 'Y' -> 0xCCFFCC00L
        'C' -> 0xCC32ADE6L; else -> 0xCCFF9500L   // O / default = orange
    }
    private fun colorFill(c: Char): Long = when (c.uppercaseChar()) {
        'R', 'O' -> 0x99FF3B30L; 'G' -> 0x9934C759L; 'B' -> 0x990A84FFL; 'Y' -> 0x99FFCC00L
        'C' -> 0x9932ADE6L; else -> 0x99FF9500L
    }

    /** Square index (0..63) → algebraic, for writing arrows/highlights into PGN. */
    private fun idxAlg(i: Int): String = Square(i % 8, i / 8).algebraic
    /** 8-digit ARGB hex of a stored colour (lower 32 bits) for the exact private markup. */
    private fun hex8(color: Long): String = String.format("%08X", color and 0xFFFFFFFFL)

    /**
     * Extracts board annotations from a comment onto [node] and returns the remaining plain text.
     * Prefers RamaChess's exact private tags ([%rcal]/[%rcsl] — full ARGB, lossless round-trip);
     * falls back to lichess [%cal]/[%csl] (single-letter colours) for PGNs from other apps. All
     * [%...] markup is stripped from the returned comment.
     */
    private fun extractAnnotations(node: MoveNode, comment: String): String {
        val rcal = Regex("\\[%rcal\\s+([^\\]]*)\\]").find(comment)
        val rcsl = Regex("\\[%rcsl\\s+([^\\]]*)\\]").find(comment)
        if (rcal != null) {
            for (item in rcal.groupValues[1].split(",")) {
                val p = item.trim().split("-"); if (p.size < 3) continue
                val f = p[0].toIntOrNull(); val t = p[1].toIntOrNull(); val c = p[2].toLongOrNull(16)
                if (f != null && t != null && c != null && f in 0..63 && t in 0..63) node.arrows.add(SerArrow(f, t, c))
            }
        } else {
            Regex("\\[%cal\\s+([^\\]]*)\\]").findAll(comment).forEach { mm ->
                for (item in mm.groupValues[1].split(",")) {
                    val s = item.trim(); if (s.length < 5) continue
                    val f = Square.fromAlgebraic(s.substring(1, 3)) ?: continue
                    val t = Square.fromAlgebraic(s.substring(3, 5)) ?: continue
                    node.arrows.add(SerArrow(f.rank * 8 + f.file, t.rank * 8 + t.file, colorArrow(s[0])))
                }
            }
        }
        if (rcsl != null) {
            for (item in rcsl.groupValues[1].split(",")) {
                val p = item.trim().split("-"); if (p.size < 2) continue
                val i = p[0].toIntOrNull(); val c = p[1].toLongOrNull(16)
                if (i != null && c != null && i in 0..63) node.fills[i] = c
            }
        } else {
            Regex("\\[%csl\\s+([^\\]]*)\\]").findAll(comment).forEach { mm ->
                for (item in mm.groupValues[1].split(",")) {
                    val s = item.trim(); if (s.length < 3) continue
                    val sq = Square.fromAlgebraic(s.substring(1, 3)) ?: continue
                    node.fills[sq.rank * 8 + sq.file] = colorFill(s[0])
                }
            }
        }
        return comment.replace(Regex("\\[%[^\\]]*\\]"), "").replace(Regex("\\s+"), " ").trim()
    }

    /** Nearest single-letter lichess colour for an exact ARGB (used only for the interop [%cal]/[%csl]). */
    private fun colorLetter(color: Long): Char {
        val rgb = color and 0xFFFFFFL
        val r = (rgb shr 16).toInt(); val g = (rgb shr 8 and 0xFF).toInt(); val b = (rgb and 0xFF).toInt()
        val palette = listOf(
            'R' to Triple(0xFF, 0x3B, 0x30), 'G' to Triple(0x34, 0xC7, 0x59),
            'B' to Triple(0x00, 0x7A, 0xFF), 'Y' to Triple(0xFF, 0xCC, 0x00),
            'O' to Triple(0xFF, 0x95, 0x00), 'C' to Triple(0x32, 0xAD, 0xE6)
        )
        return palette.minByOrNull { (_, t) ->
            val dr = r - t.first; val dg = g - t.second; val db = b - t.third
            dr * dr + dg * dg + db * db
        }!!.first
    }

    /** A move's comment with its arrows/highlights appended as PGN markup (interop + exact). */
    private fun exportComment(n: MoveNode): String {
        val sb = StringBuilder(n.comment.trim())
        fun space() { if (sb.isNotEmpty()) sb.append(' ') }
        if (n.arrows.isNotEmpty()) {
            space(); sb.append("[%cal ").append(n.arrows.joinToString(",") { "${colorLetter(it.color)}${idxAlg(it.from)}${idxAlg(it.to)}" }).append(']')
            sb.append(" [%rcal ").append(n.arrows.joinToString(",") { "${it.from}-${it.to}-${hex8(it.color)}" }).append(']')
        }
        if (n.fills.isNotEmpty()) {
            space(); sb.append("[%csl ").append(n.fills.entries.joinToString(",") { "${colorLetter(it.value)}${idxAlg(it.key)}" }).append(']')
            sb.append(" [%rcsl ").append(n.fills.entries.joinToString(",") { "${it.key}-${hex8(it.value)}" }).append(']')
        }
        // A '}' inside a comment would end the PGN comment early and corrupt everything after it.
        return sb.toString().replace('}', ')').trim()
    }

    private fun appendComment(node: MoveNode, raw: String) {
        val text = extractAnnotations(node, raw)
        if (text.isBlank()) return
        node.comment = if (node.comment.isBlank()) text else "${node.comment} $text"
    }

    /**
     * Loads a PGN — including nested variations, comments and !/? annotations — into this tree,
     * replacing its contents. The simple importer used before only walked a flat mainline, so
     * everything in parentheses or braces was silently dropped on paste; this rebuilds the real
     * tree. Returns true if at least one move was parsed. Headers are applied separately by the
     * caller (this only handles the movetext + a leading [FEN] setup position).
     */
    fun loadPgnTree(pgn: String): Boolean {
        val fen = Regex("\\[FEN\\s+\"([^\"]*)\"\\]").find(pgn)?.groupValues?.get(1)
        if (fen != null && fen.contains('/')) loadFromFen(fen.trim()) else reset()

        // Only a real header line is dropped: [Tag "value"]. Dropping every line that merely
        // BEGINS with "[" also removed a wrapped comment line such as `[%csl Rd5]} 7. d5 ...`:
        // its closing brace went with it, the comment swallowed the moves after it, and the
        // game stopped loading there (the "only 50 moves came" imports).
        val headerLine = Regex("^\\s*\\[[A-Za-z0-9_]+\\s+\".*\"\\]\\s*$")
        val movetext = pgn.lines().filterNot { headerLine.matches(it) }.joinToString("\n")
        val tokens = tokenizePgn(movetext)

        val saved = ArrayDeque<MoveNode>()   // cursor positions saved at each '('
        var cursor = root
        var last: MoveNode? = null           // the move just played (variations/comments attach here)
        var any = false

        for (raw in tokens) {
            when {
                raw == "(" -> {
                    // A variation is an alternative to `last`, branching from the position before it.
                    saved.addLast(cursor)
                    cursor = last?.parent ?: cursor
                }
                raw == ")" -> {
                    cursor = saved.removeLastOrNull() ?: root
                    last = if (cursor.isRoot) null else cursor
                }
                raw.startsWith("{") -> {
                    val c = raw.removePrefix("{").removeSuffix("}").trim()
                    // A comment before the first move annotates the start position (root).
                    if (c.isNotEmpty()) appendComment(last ?: root, c)
                }
                raw.startsWith("$") -> nagToGlyph(raw)?.let { g -> last?.let { if (!it.san.endsWith(g)) it.san += g } }
                else -> {
                    var s = raw.replace(Regex("^\\d+\\.(\\.\\.)?"), "").trim()
                    if (s.isEmpty()) continue
                    if (s == "1-0" || s == "0-1" || s == "1/2-1/2" || s == "½-½" || s == "*") {
                        headers["Result"] = if (s == "½-½") "1/2-1/2" else s; continue
                    }
                    val glyphs = Regex("[!?]{1,2}$").find(s)?.value ?: ""
                    val node = playSanFrom(cursor, s)
                    if (node != null) {
                        if (glyphs.isNotEmpty() && !node.san.endsWith(glyphs)) node.san += glyphs
                        cursor = node; last = node; any = true
                    }
                }
            }
        }
        current = root
        return any
    }

    // ── Inline move-list tokens (1-line notation with variation parentheses) ──
    data class Token(val text: String, val node: MoveNode?, val selected: Boolean, val variationDepth: Int, val isComment: Boolean = false)

    fun tokens(): List<Token> {
        val out = ArrayList<Token>()
        fun fmt(n: MoveNode, forceNum: Boolean): String {
            return if (n.isWhiteMove) "${n.moveNumber}. ${n.san}"
            else if (forceNum) "${n.moveNumber}... ${n.san}" else n.san
        }
        fun walk(start: MoveNode, depth: Int) {
            var n = start
            var forceNum = true
            while (n.children.isNotEmpty()) {
                val main = n.children[0]
                out.add(Token(fmt(main, forceNum), main, main == current, depth))
                if (main.comment.isNotBlank()) out.add(Token(main.comment, null, false, depth, isComment = true))
                for (v in n.children.drop(1)) {
                    out.add(Token("(", null, false, depth + 1))
                    out.add(Token(fmt(v, true), v, v == current, depth + 1))
                    if (v.comment.isNotBlank()) out.add(Token(v.comment, null, false, depth + 1, isComment = true))
                    walk(v, depth + 1)
                    out.add(Token(")", null, false, depth + 1))
                }
                // after a comment the next move needs its number repeated
                forceNum = main.comment.isNotBlank()
                n = main
            }
        }
        walk(root, 0)
        return out
    }

    // ── PGN with variations ──
    fun toPgn(): String {
        val sb = StringBuilder()
        for ((k, v) in headers) if (v.isNotBlank() || k == "Result") sb.append("[$k \"$v\"]\n")
        // Branding is added on export only — the website link and app name always travel with a
        // copied/shared PGN, but they are NOT part of the editable Game Details headers.
        sb.append("[Site \"$PGN_SITE\"]\n")
        sb.append("[Annotator \"$PGN_APP\"]\n")
        sb.append("\n")
        fun fmt(n: MoveNode, forceNum: Boolean): String =
            if (n.isWhiteMove) "${n.moveNumber}. ${n.san}"
            else if (forceNum) "${n.moveNumber}... ${n.san}" else n.san
        fun walk(start: MoveNode) {
            var n = start; var forceNum = true
            while (n.children.isNotEmpty()) {
                val main = n.children[0]
                sb.append(fmt(main, forceNum)).append(' ')
                val c = exportComment(main); if (c.isNotBlank()) sb.append("{$c} ")
                for (v in n.children.drop(1)) { sb.append("( "); walkFrom(v); sb.append(") ") }
                forceNum = main.children.size > 1 || c.isNotBlank()
                n = main
            }
        }
        fun walkFromImpl(v: MoveNode) {
            sb.append(if (v.isWhiteMove) "${v.moveNumber}. ${v.san}" else "${v.moveNumber}... ${v.san}").append(' ')
            val c = exportComment(v); if (c.isNotBlank()) sb.append("{$c} ")
            walk(v)
        }
        walkFromRef = ::walkFromImpl
        // Annotations / comment on the start position itself go in a comment before move 1.
        val rootC = exportComment(root); if (rootC.isNotBlank()) sb.append("{$rootC} ")
        walk(root)
        sb.append(headers["Result"] ?: "*")
        return sb.toString().trim()
    }
    private var walkFromRef: ((MoveNode) -> Unit)? = null
    private fun walkFrom(v: MoveNode) { walkFromRef?.invoke(v) }

    // ── JSON serialize / deserialize (full tree + annotations + headers) ──
    fun toJson(): String {
        val o = JSONObject()
        val h = JSONObject(); for ((k, v) in headers) h.put(k, v); o.put("headers", h)
        o.put("root", nodeToJson(root))
        o.put("currentId", current.id)
        return o.toString()
    }

    private fun nodeToJson(n: MoveNode): JSONObject {
        val o = JSONObject()
        o.put("id", n.id); o.put("ply", n.ply); o.put("fen", n.fen); o.put("san", n.san)
        n.fromSq?.let { o.put("from", it.rank * 8 + it.file) }
        n.toSq?.let { o.put("to", it.rank * 8 + it.file) }
        n.color?.let { o.put("color", if (it == PieceColor.WHITE) "w" else "b") }
        n.promotion?.let { o.put("promo", it.toString()) }
        n.evalWhite?.let { o.put("eval", it) }
        if (n.comment.isNotBlank()) o.put("comment", n.comment)
        n.quality?.let { o.put("quality", it.id) }
        if (n.arrows.isNotEmpty()) {
            val arr = JSONArray()
            for (a in n.arrows) arr.put(JSONArray().put(a.from).put(a.to).put(a.color))
            o.put("arrows", arr)
        }
        if (n.fills.isNotEmpty()) {
            val f = JSONObject(); for ((k, v) in n.fills) f.put(k.toString(), v); o.put("fills", f)
        }
        if (n.children.isNotEmpty()) {
            val c = JSONArray(); for (ch in n.children) c.put(nodeToJson(ch)); o.put("children", c)
        }
        return o
    }

    companion object {
        fun fromJson(json: String): GameTree? {
            return try {
                val o = JSONObject(json)
                val t = GameTree()
                val h = o.optJSONObject("headers")
                if (h != null) for (k in h.keys()) t.headers[k] = h.optString(k)
                var maxId = 0
                val byId = HashMap<Int, MoveNode>()
                fun parse(jo: JSONObject, parent: MoveNode?): MoveNode {
                    val id = jo.optInt("id")
                    maxId = maxOf(maxId, id)
                    val node = MoveNode(
                        id, parent, jo.optInt("ply"), jo.optString("fen"),
                        jo.optString("san"),
                        if (jo.has("from")) idxSq(jo.optInt("from")) else null,
                        if (jo.has("to")) idxSq(jo.optInt("to")) else null,
                        if (jo.has("color")) (if (jo.optString("color") == "w") PieceColor.WHITE else PieceColor.BLACK) else null,
                        if (jo.has("promo")) jo.optString("promo").firstOrNull() else null
                    )
                    if (jo.has("eval")) node.evalWhite = jo.optDouble("eval")
                    node.comment = jo.optString("comment", "")
                    if (jo.has("quality")) node.quality = MoveQuality.values().firstOrNull { it.id == jo.optString("quality") }
                    jo.optJSONArray("arrows")?.let { ar ->
                        for (i in 0 until ar.length()) { val a = ar.getJSONArray(i); node.arrows.add(SerArrow(a.getInt(0), a.getInt(1), a.getLong(2))) }
                    }
                    jo.optJSONObject("fills")?.let { f -> for (k in f.keys()) node.fills[k.toInt()] = f.getLong(k) }
                    byId[id] = node
                    jo.optJSONArray("children")?.let { c -> for (i in 0 until c.length()) node.children.add(parse(c.getJSONObject(i), node)) }
                    return node
                }
                t.root = parse(o.getJSONObject("root"), null)
                t.nextId = maxId + 1
                t.current = byId[o.optInt("currentId", 0)] ?: t.root
                t
            } catch (_: Exception) { null }
        }

        private fun idxSq(i: Int): Square = Square(i % 8, i / 8)
    }
}
