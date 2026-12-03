package com.ramachess.app.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import jcompat.io.File
import jcompat.io.FileOutputStream
import jcompat.io.IOException
import jcompat.net.URLEncoder
import jcompat.util.concurrent.Callable
import jcompat.util.concurrent.Executors
import jcompat.lang.Thread
import kotlin.concurrent.Volatile
import jcompat.lang.synchronized
import jcompat.lang.javaClass
import jcompat.text.Charsets
import jcompat.lang.Integer

/**
 * The big values that used to live inside `ramachess_prefs`, each in its own file under
 * `files/prefs-files/`.
 *
 * ## Why
 *
 * SharedPreferences keeps its whole XML in memory: the first read parses all of it (on the main
 * thread, AppSettings.init runs in Application.onCreate), every apply() rewrites all of it, and
 * Activity.onStop waits for those rewrites on the main thread. A few MB of review history in there
 * made every small setting pay for it, and Play reports the result as ANRs at start-up.
 *
 * ## Two kinds of value
 *
 * - **[get] / [put]**: one value per file, for callers that read synchronously on the main thread.
 *   The value is read from a memory copy, which the background thread fills at start-up (the same
 *   memory prefs used to hold). Writes change the memory copy at once and reach the disk on the
 *   background thread, so a read straight after a write sees it, as with apply().
 * - **[botAppend] / [botLog] / [botClear]**: the bot chat log, one file per bot, never kept in
 *   memory. Every line goes through the background thread.
 *
 * ## Migration
 *
 * [start] queues it before anything else can reach the queue. There is no "done" flag: a key still
 * in prefs is simply not migrated yet, so a kill at any point is picked up on the next launch. A key
 * leaves prefs only after its file is on disk (written, synced, renamed). If a file already exists
 * it is newer than the prefs copy and wins; the bot log is merged instead, so a retry loses nothing.
 */
internal object PrefsFiles {
    private const val DIR = "prefs-files"
    private const val BOT_DIR = "bot-chat"
    private const val BOT_CAP = 300
    private const val BOT_UNPARSED = "_legacy_unparsed.txt"

    @Volatile private var dir: File? = null
    @Volatile private var legacy: SharedPreferences? = null

    private val lock = Any()
    /** Key -> value. A null value is a known "nothing stored", as opposed to a key not read yet. */
    private val cache = HashMap<String, String?>()
    /** Keys with a write queued: many writes of one key before the queue gets to it become one. */
    private val dirty = HashSet<String>()

    /** One thread, so the writes of a key stay in order and migration finishes before anything queued later. */
    private val io = Executors.newSingleThreadExecutor { r ->
        Thread(r, "prefs-files").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 }
    }

    /** Opens the store, then moves [keys] and the bot log [botKey] out of [prefs] and pre-reads [keys]. */
    fun start(context: Context, prefs: SharedPreferences, keys: List<String>, botKey: String) {
        if (dir != null) return
        legacy = prefs
        dir = File(context.filesDir, DIR)
        io.execute {
            migrate(prefs, keys, botKey)
            keys.forEach { key ->
                try { get(key) } catch (t: Throwable) { note("warm $key", t) }
            }
        }
    }

    // ── one value per file ───────────────────────────────────────────────

    /** The stored value or null. A memory read once the start-up pre-read is done. */
    fun get(key: String): String? {
        synchronized(lock) { if (cache.containsKey(key)) return cache[key] }
        val value = load(key)       // outside the lock: a big file must not hold up a writer on Main
        synchronized(lock) {
            if (!cache.containsKey(key)) cache[key] = value   // a put() that came meanwhile is newer
            return cache[key]
        }
    }

    /** Store [value], or remove the value when it is null. Returns at once. Does nothing before [start]. */
    fun put(key: String, value: String?) {
        if (dir == null) return
        CloudBackup.saved(key, value)   // the user's notes also go to their iCloud (dec03)
        synchronized(lock) {
            cache[key] = value
            if (!dirty.add(key)) return     // a write is already queued, and it takes the newest value
        }
        io.execute { flush(key) }
    }

    /**
     * Prefs first, then the file: migration writes the file BEFORE it removes the key, so this order
     * cannot miss a value that is moving while it reads.
     */
    private fun load(key: String): String? {
        val old = try { legacy?.getString(key, null) } catch (_: ClassCastException) { null }
        val f = file(key) ?: return old
        if (!f.exists()) return old
        return try {
            f.readText()
        } catch (e: IOException) {
            // Reported as "nothing stored", the next write would replace it. Keep the bytes aside.
            note("read $key", e)
            f.renameTo(File(f.parentFile, f.name + ".bad"))
            old
        }
    }

    private fun flush(key: String) {
        val value = synchronized(lock) { dirty.remove(key); cache[key] }
        try {
            val f = file(key) ?: return
            if (value != null) {
                atomicWrite(f, value)
            } else {
                f.delete()
                // only after a failed migration; otherwise the deleted value returns next launch
                legacy?.takeIf { it.contains(key) }?.edit()?.remove(key)?.apply()
            }
        } catch (t: Throwable) {
            // The memory copy still has it and the next write of this key tries again.
            note("write $key", t)
        }
    }

    private fun file(key: String): File? = dir?.let { File(it, "$key.json") }

    // ── migration ────────────────────────────────────────────────────────

    private fun migrate(prefs: SharedPreferences, keys: List<String>, botKey: String) {
        val moved = ArrayList<String>()
        keys.filter { prefs.contains(it) }.forEach { key ->
            try {
                val value = get(key)    // the file if one exists, else the prefs value
                val f = file(key) ?: return@forEach
                if (value != null) atomicWrite(f, value) else f.delete()
                moved += key
            } catch (t: Throwable) {
                note("migrate $key", t)     // stays in prefs, next launch tries again
            }
        }
        if (prefs.contains(botKey) && migrateBotLog(prefs, botKey)) moved += botKey
        if (moved.isEmpty()) return
        // commit: we are on the background thread, and this is the write that shrinks the XML
        val edit = prefs.edit()
        moved.forEach { edit.remove(it) }
        if (!edit.commit()) note("migrate", IOException("prefs commit failed"))
    }

    private fun migrateBotLog(prefs: SharedPreferences, botKey: String): Boolean {
        return try {
            val raw = prefs.getString(botKey, null) ?: return true
            val all = try {
                JSONObject(raw)
            } catch (e: JSONException) {
                // The old code read this as "no chat" too. Still not thrown away.
                botDir()?.let { atomicWrite(File(it, BOT_UNPARSED), raw) } ?: return false
                note("bot log unparsed", e)
                return true
            }
            all.keys().forEach { botId ->
                val rows = all.optJSONArray(botId) ?: return@forEach
                val f = botFile(botId) ?: return false
                atomicWrite(f, mergeBot(rows, readBot(f)).toString())
            }
            true
        } catch (t: Throwable) {
            note("migrate bot log", t)
            false
        }
    }

    /** [old] first, then the [current] lines it lacks; a retried migration adds nothing twice. Newest [BOT_CAP] kept. */
    private fun mergeBot(old: JSONArray, current: JSONArray): JSONArray {
        val seen = HashSet<String>()
        val rows = ArrayList<JSONObject>()
        for (arr in listOf(old, current)) {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (seen.add("${o.optLong("ts")}|${o.optString("addr")}|${o.optString("m")}")) rows += o
            }
        }
        val out = JSONArray()
        rows.takeLast(BOT_CAP).forEach { out.put(it) }
        return out
    }

    // ── bot chat log ─────────────────────────────────────────────────────

    /** Add one line to [botId]'s log. Returns at once. The same line twice in a row is stored once. */
    fun botAppend(botId: String, addr: String, text: String, ts: Long) {
        val f = botFile(botId) ?: return
        io.execute {
            try {
                val arr = readBot(f)
                if (arr.length() > 0 && arr.optJSONObject(arr.length() - 1)?.optString("m") == text) return@execute
                val out = JSONArray()
                for (i in maxOf(0, arr.length() - BOT_CAP + 1) until arr.length()) out.put(arr.get(i))
                out.put(JSONObject().put("addr", addr).put("m", text).put("ts", ts))
                atomicWrite(f, out.toString())
            } catch (t: Throwable) {
                note("bot append", t)
            }
        }
    }

    /** [botId]'s log, oldest first. BLOCKS until the queue reaches it, so never call this on the main thread. */
    fun botLog(botId: String): JSONArray {
        val f = botFile(botId) ?: return JSONArray()
        return io.submit(Callable<JSONArray> { readBot(f) }).get()
    }

    fun botClear(botId: String) {
        val f = botFile(botId) ?: return
        io.execute { f.delete() }
    }

    private fun readBot(f: File): JSONArray = try {
        if (f.exists()) JSONArray(f.readText()) else JSONArray()
    } catch (e: Exception) {
        note("bot read", e)
        JSONArray()
    }

    private fun botDir(): File? = dir?.let { File(it, BOT_DIR) }

    /** Bot ids become filenames, so they are encoded: nothing in an id can leave the folder. */
    private fun botFile(botId: String): File? {
        val d = botDir() ?: return null
        val safe = URLEncoder.encode(botId, "UTF-8").replace(".", "%2E").replace("*", "%2A")
        val name = if (safe.length <= 200) safe else safe.take(180) + "-" + Integer.toHexString(botId.hashCode())
        return File(d, "$name.json")
    }

    // ── plumbing ─────────────────────────────────────────────────────────

    /**
     * Temp file + sync + rename: a kill at any moment leaves the old file or the new one, never half
     * of one. The sync matters because migration deletes the only other copy straight after.
     */
    private fun atomicWrite(f: File, text: String) {
        f.parentFile?.mkdirs()
        val tmp = File(f.parentFile, f.name + ".tmp")
        FileOutputStream(tmp).use { out ->
            val w = out.writer(Charsets.UTF_8)
            w.write(text)
            w.flush()
            out.fd.sync()
        }
        if (!tmp.renameTo(f)) throw IOException("rename failed: ${f.name}")
    }

    private fun note(what: String, t: Throwable) {
        runCatching { DiagLog.log("PrefsFiles", "$what: ${t.javaClass.simpleName}") }
    }
}
