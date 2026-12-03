package com.ramachess.app.data.content

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import jcompat.io.File
import jcompat.util.concurrent.TimeUnit
import jcompat.lang.System
import jcompat.coroutines.IO
import kotlin.concurrent.Volatile

/**
 * Server-driven content (owner, oct22: "I will call and it will automatically get updated. No app update
 * required."). The catalogs the Training screens show live on ramachess.com, not in the APK:
 *
 *   https://ramachess.com/api/content/version.php      every section's version (tiny; asked on screen open)
 *   https://ramachess.com/api/content/get.php?s=<sec>  one section: practice | training | book
 *
 * The owner changes them with ~/content-admin.php on the server (tools/content/README.md). The phone keeps
 * the last good copy of each section in filesDir/content/ and uses it when the network fails.
 */
object ContentApi {
    private const val BASE = "https://ramachess.com/api/content/"
    private const val UA = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
    /** The version list is asked again at most this often (every screen open would be too chatty). */
    private const val VERSIONS_TTL_MS = 2 * 60 * 1000L

    internal val http by lazy {
        OkHttpClient.Builder()
            .certificatePinner(com.ramachess.app.data.remote.NetSecurity.pinner)
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor { c -> c.proceed(c.request().newBuilder().header("User-Agent", UA).build()) }
            .build()
    }

    @Volatile private var versions: JSONObject? = null
    @Volatile private var versionsAt = 0L
    private val versionsLock = Mutex()

    /** Every section's version, or null when the server cannot be reached. */
    suspend fun versions(): JSONObject? = versionsLock.withLock {
        val now = System.currentTimeMillis()
        versions?.takeIf { now - versionsAt < VERSIONS_TTL_MS }?.let { return@withLock it }
        val v = withContext(Dispatchers.IO) {
            runCatching {
                http.newCall(Request.Builder().url(BASE + "version.php").build()).execute().use { r ->
                    if (!r.isSuccessful) null else JSONObject(r.body?.string().orEmpty()).takeIf { it.optBoolean("ok") }?.optJSONObject("v")
                }
            }.getOrNull()
        }
        if (v != null) { versions = v; versionsAt = now }
        v ?: versions
    }

    /** One section's server version ("practice", "openings", "gambit_trainer", ...); null = unknown. */
    suspend fun version(key: String): String? = versions()?.optString(key)?.takeIf { it.isNotBlank() }

    /** A Tactics & Strategy player's game-list version (changes when its games change). */
    suspend fun gamesVersion(slug: String): String? = versions()?.optJSONObject("tgames")?.optString(slug)?.takeIf { it.isNotBlank() }

    internal fun fetch(section: String): String? = runCatching {
        http.newCall(Request.Builder().url(BASE + "get.php?s=" + section).build()).execute().use { r ->
            if (!r.isSuccessful) null else r.body?.string()
        }
    }.getOrNull()

    /**
     * The "anything new?" stamp of a copy kept on the phone, stored next to it as `<name>.ver`, so the
     * screens that keep their own copies (Opening/Gambit Trainer, Endgames, Tactics lists) can tell when
     * the server changed - without waiting out their one-day reuse window.
     */
    fun savedVersion(file: File): String? = runCatching { File(file.path + ".ver").takeIf { it.exists() }?.readText()?.trim() }.getOrNull()
    fun saveVersion(file: File, v: String?) { runCatching { if (v.isNullOrBlank()) File(file.path + ".ver").delete() else File(file.path + ".ver").writeText(v) } }

    /** True when the server says [key] changed since [file] was saved (false when the server is unknown). */
    suspend fun changedSince(key: String, file: File): Boolean {
        val v = version(key) ?: return false
        return v != savedVersion(file)
    }
}

/**
 * One server section kept on the phone: `filesDir/content/<section>.json` (+ `.ver`).
 * [load] = the copy on the phone at once, then the server when its version moved (or there is no copy).
 */
class ContentSection(private val section: String) {
    private fun file(ctx: Context) = File(File(ctx.applicationContext.filesDir, "content").apply { mkdirs() }, "$section.json")
    private val lock = Mutex()

    /** The copy on the phone (null when there is none yet). */
    fun cached(ctx: Context): String? = runCatching { file(ctx).takeIf { it.exists() }?.readText() }.getOrNull()

    /**
     * Fetches the section when the server has a newer version than the phone (or the phone has none).
     * [accept] parses + applies the JSON and says whether it was good; only a good copy is saved.
     * Returns true when a new copy was applied.
     */
    suspend fun refresh(ctx: Context, force: Boolean = false, accept: (String) -> Boolean): Boolean = lock.withLock {
        withContext(Dispatchers.IO) {
            val f = file(ctx)
            val server = ContentApi.version(section)
            val have = ContentApi.savedVersion(f)
            if (!force && f.exists() && (server == null || server == have)) return@withContext false
            val body = ContentApi.fetch(section) ?: return@withContext false
            val ok = runCatching { accept(body) }.getOrDefault(false)
            if (ok) {
                runCatching { f.writeText(body) }
                // the version sits at the head of every section ({"ok":..,"section":..,"version":"..", ...}):
                // read it there instead of parsing a 650 KB book a second time
                val v = Regex("\"version\"\\s*:\\s*\"([^\"]*)\"").find(body.take(300))?.groupValues?.get(1)
                ContentApi.saveVersion(f, v ?: server)
            }
            ok
        }
    }
}
