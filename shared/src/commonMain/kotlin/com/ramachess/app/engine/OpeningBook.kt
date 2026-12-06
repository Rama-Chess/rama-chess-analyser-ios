package com.ramachess.app.engine

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.concurrent.Volatile
import jcompat.coroutines.IO
import jcompat.lang.toByteArray
import jcompat.text.Charsets

/**
 * The real Lichess openings book (the website analyser's window.LICHESS_OPENINGS). Provides opening
 * name/ECO lookup and known continuations, keyed by the short FEN (board + turn + castling +
 * en-passant), matching the website.
 *
 * Server-driven (owner, oct22): the book is no longer bundled in the APK (it was assets/openings.json,
 * 650 KB). It comes from https://ramachess.com/api/content/get.php?s=book, the last good copy is kept
 * in filesDir/content/book.json, and a new copy is fetched only when the server's version changes.
 * Before the very first download (first start with no network) the book is simply empty: the
 * Analyser shows no opening name until then.
 *
 * Master book (owner nov06: "Book moves are very little. Expand it to real book moves"): the named list
 * only knows positions that HAVE an opening name, so a normal master move ten moves deep was not "book".
 * Section `bookm` (api/content/get.php?s=bookm, filesDir/content/bookm.json) holds every position that
 * was reached in at least N (= 5) games of OUR master Opening Explorer (api/explorer.php?db=masters,
 * GM games, first 30 plies; built by tools/book-master-nov06/build_explorer.py). [isBook] = named
 * book OR master book.
 */
object OpeningBook {
    private const val TAG = "OpeningBook"

    data class Entry(val name: String?, val eco: String?)
    /** [games] / [sharePct] = from the master explorer (0 = a move of the named list, which has no counts). */
    data class Continuation(val uci: String, val san: String, val leadsTo: String?, val games: Long = 0, val sharePct: Int = 0)

    @Volatile private var positions: HashMap<String, IntArray> = HashMap()
    @Volatile private var children: HashMap<String, List<Continuation>> = HashMap()
    @Volatile private var names: List<String> = emptyList()
    @Volatile private var ecos: List<String> = emptyList()

    @Volatile
    var loaded = false
        private set
    @Volatile private var started = false

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val store = com.ramachess.app.data.content.ContentSection("book")
    private val masterStore = com.ramachess.app.data.content.ContentSection("bookm")

    /** Sorted 48-bit position hashes of the master book (see [masterHash]); empty until loaded. */
    @Volatile private var master: LongArray = LongArray(0)
    @Volatile var masterLoaded = false
        private set
    @Volatile private var masterStarted = false

    fun load(context: Context) {
        loadMaster(context)
        if (started) return
        started = true
        val ctx = context.applicationContext
        scope.launch {
            try {
                // 1) the copy on the phone, at once
                store.cached(ctx)?.let { runCatching { apply(it) } }
                // 2) the server, when its book is newer (or the phone has none)
                store.refresh(ctx) { apply(it) }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load opening book", e)
            } finally {
                if (!loaded) started = false   // nothing yet: the next screen that asks tries again
            }
        }
    }

    private fun loadMaster(context: Context) {
        if (masterStarted) return
        masterStarted = true
        val ctx = context.applicationContext
        scope.launch {
            try {
                masterStore.cached(ctx)?.let { runCatching { applyMaster(it) } }
                masterStore.refresh(ctx) { applyMaster(it) }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load master book", e)
            } finally {
                if (!masterLoaded) masterStarted = false
            }
        }
    }

    /**
     * Parses `{ok, version, data:{v, alg:"md5-48", n, h}}`: h = base64 of the sorted 48-bit hashes,
     * 6 bytes each, big-endian.
     */
    private fun applyMaster(txt: String): Boolean {
        val root = JSONObject(txt).let { it.optJSONObject("data") ?: it }
        if (root.optString("alg") != "md5-48") return false
        val raw = android.util.Base64.decode(root.getString("h"), android.util.Base64.DEFAULT)
        val n = raw.size / 6
        if (n == 0) return false
        val arr = LongArray(n)
        for (i in 0 until n) {
            var v = 0L
            for (j in 0 until 6) v = (v shl 8) or (raw[i * 6 + j].toLong() and 0xFF)
            arr[i] = v
        }
        // the server sends them sorted; make sure (binary search depends on it)
        for (i in 1 until n) if (arr[i] < arr[i - 1]) { arr.sort(); break }
        master = arr
        masterLoaded = true
        Log.i(TAG, "Master book loaded: $n positions")
        return true
    }

    /**
     * The master book's key = the server explorer's rcx_key_string(fen) (api/_explorer_lib.php), so app
     * and server agree: "<placement> <w|b> <castling>", castling cleaned (a right counts only when the
     * king and that rook are still on their squares; order KQkq; none = "-"), no en passant, no counters.
     * Hash = rcx_hex_key = md5 hex; the book keeps the first 12 hex digits (48 bits).
     * Test vectors (checked against the live server + tools/book-master-nov06):
     *   start position                                                     -> 0x0249272af3fc
     *   1.e4  "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1"   -> 0x1d52da4bc9f4
     *   Najdorf 5...a6 "rnbqkb1r/1p2pppp/p2p1n2/8/3NP3/2N5/PPP2PPP/R1BQKB1R w KQkq - 0 6" -> 0x9042b891707a
     */
    private val WS = Regex("""\s+""")
    private val DOTS = Regex("""\.+""")

    internal fun masterKey(fen: String): String? {
        val p = fen.trim().replace('_', ' ').split(WS)
        val place = p.getOrNull(0)?.takeIf { it.isNotEmpty() } ?: return null
        val rows = place.split('/')
        if (rows.size != 8) return null
        val board = ArrayList<String>(8)            // rank 8 .. rank 1, files a..h
        for (row in rows) {
            val sb = StringBuilder()
            for (ch in row) {
                when {
                    ch in '1'..'8' -> repeat(ch - '0') { sb.append('.') }
                    ch in "pnbrqkPNBRQK" -> sb.append(ch)
                    else -> return null
                }
            }
            if (sb.length != 8) return null
            board.add(sb.toString())
        }
        if (place.count { it == 'K' } != 1 || place.count { it == 'k' } != 1) return null
        val canon = board.joinToString("/") { r -> DOTS.replace(r) { m -> m.value.length.toString() } }
        val side = if (p.getOrNull(1)?.lowercase() == "b") "b" else "w"
        val cas = p.getOrNull(2) ?: "-"
        fun sq(file: Char, rank: Int) = board[8 - rank][file - 'a']
        val out = StringBuilder()
        if ('K' in cas && sq('e', 1) == 'K' && sq('h', 1) == 'R') out.append('K')
        if ('Q' in cas && sq('e', 1) == 'K' && sq('a', 1) == 'R') out.append('Q')
        if ('k' in cas && sq('e', 8) == 'k' && sq('h', 8) == 'r') out.append('k')
        if ('q' in cas && sq('e', 8) == 'k' && sq('a', 8) == 'r') out.append('q')
        return "$canon $side ${if (out.isEmpty()) "-" else out}"
    }

    /** The first 48 bits of md5(key) (= the first 12 hex digits of the server's rcx_hex_key). */
    internal fun masterHash(key: String): Long {
        val d = jcompat.security.MessageDigest.getInstance("MD5").digest(key.toByteArray(Charsets.UTF_8))
        var v = 0L
        for (j in 0 until 6) v = (v shl 8) or (d[j].toLong() and 0xFF)
        return v
    }

    /** True when the position was reached in at least N master games (false until `bookm` is loaded). */
    fun isMasterBook(fen: String): Boolean {
        val m = master
        if (m.isEmpty()) return false
        val key = masterKey(fen) ?: return false
        // a lookup never takes the app down (dec06: a missing MD5 here crashed the Analyser on open)
        return runCatching { jcompat.util.Arrays.binarySearch(m, masterHash(key)) >= 0 }.getOrDefault(false)
    }

    /** Parses a `{ok, version, data:{positions, children, names, ecos}}` section and swaps it in. */
    private fun apply(txt: String): Boolean {
        val root = JSONObject(txt).let { it.optJSONObject("data") ?: it }

        val namesArr = root.getJSONArray("names")
        val newNames = List(namesArr.length()) { namesArr.optString(it) }
        val ecosArr = root.getJSONArray("ecos")
        val newEcos = List(ecosArr.length()) { ecosArr.optString(it) }

        val posObj = root.getJSONObject("positions")
        val pos = HashMap<String, IntArray>(posObj.length() * 2)
        val pk = posObj.keys()
        while (pk.hasNext()) {
            val k = pk.next()
            val a = posObj.getJSONArray(k)
            pos[k] = intArrayOf(a.optInt(0, -1), a.optInt(1, -1))
        }

        val chObj = root.getJSONObject("children")
        val ch = HashMap<String, List<Continuation>>(chObj.length() * 2)
        val ck = chObj.keys()
        while (ck.hasNext()) {
            val k = ck.next()
            val arr = chObj.getJSONArray(k)
            val list = ArrayList<Continuation>(arr.length())
            val seen = HashSet<String>()
            for (i in 0 until arr.length()) {
                val x = arr.getJSONArray(i)
                val uci = x.optString(0)
                val san = x.optString(1)
                if (!seen.add(san)) continue
                val nameIdx = x.optInt(2, -1)
                list.add(Continuation(uci, san, newNames.getOrNull(nameIdx)))
            }
            ch[k] = list
        }
        if (pos.isEmpty()) return false
        names = newNames; ecos = newEcos; positions = pos; children = ch
        loaded = true
        Log.i(TAG, "Opening book loaded: ${positions.size} positions, ${children.size} children")
        return true
    }

    private fun fenShort(fen: String): String = fen.split(" ").take(4).joinToString(" ")

    fun lookup(fen: String): Entry? {
        val p = positions[fenShort(fen)] ?: return null
        return Entry(names.getOrNull(p[0]), ecos.getOrNull(p[1]))
    }

    /** Every opening name in the book (empty until [load] has finished). */
    fun allNames(): List<String> = names

    /** Book move = the position is in the named Lichess openings list OR in the master book. */
    fun isBook(fen: String): Boolean = positions.containsKey(fenShort(fen)) || isMasterBook(fen)

    fun continuations(fen: String): List<Continuation> = children[fenShort(fen)] ?: emptyList()
}

/**
 * owner dec05: "When opening moves are played and the Opening Explorer shows them, it must show the Book move icon in
 * move feedback and review." The explorer lists the server's master moves (api/explorer.php?db=masters, its main moves:
 * the same filter the explorer panel uses), which the app's own book does not always have. A move the explorer lists
 * for its position is a book move too. StudyApi caches the answers, so the panel and this share one request.
 */
object ExplorerBook {
    /** The explorer panel's filter (AnalyserScreen.mainBookMoves): played 5+ times and 2%+ of the games (or the top move). */
    fun mainMoves(ex: com.ramachess.app.ui.screens.study.StudyApi.Explorer): List<com.ramachess.app.ui.screens.study.StudyApi.ExMove> {
        val total = ex.total.coerceAtLeast(1L)
        return ex.moves.sortedByDescending { it.total }.filterIndexed { i, m -> m.total >= 5 && (i == 0 || m.total * 100 >= total * 2) }
    }

    private fun plain(s: String) = s.trimEnd('+', '#', '!', '?')

    /** Is [san], played in [parentFen], one of the explorer's moves there? false without internet or after move 25. */
    suspend fun isListed(parentFen: String, san: String): Boolean {
        val moveNo = parentFen.split(' ').getOrNull(5)?.toIntOrNull() ?: 1
        if (san.isEmpty() || moveNo > 25) return false
        val ex = try {
            kotlinx.coroutines.withTimeoutOrNull(5000) { com.ramachess.app.ui.screens.study.StudyApi.explorer(parentFen, "masters") }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null } ?: return false
        return mainMoves(ex).any { plain(it.san) == plain(san) }
    }
}
