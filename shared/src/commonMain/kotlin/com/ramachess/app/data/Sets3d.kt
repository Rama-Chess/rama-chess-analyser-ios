package com.ramachess.app.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ramachess.app.data.remote.NetSecurity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import jcompat.io.File
import jcompat.security.MessageDigest
import jcompat.util.concurrent.TimeUnit
import jcompat.util.zip.ZipInputStream
import jcompat.coroutines.IO
import jcompat.lang.format
import jcompat.lang.String
import jcompat.text.Charsets

/**
 * DOWNLOADABLE 3D CHESS SETS (oct26).
 *
 * The 3D board was taken out in August because its models made the APK 240 MB. It is back, but no
 * model ships in the APK any more: each set is a zip on ramachess.com, downloaded when the player
 * asks for it, into app-private storage (filesDir/sets3d/<id>/ - no other app and no file manager
 * can read it).
 *
 * Catalog: [CATALOG_URL], format documented in tools/sets3d/README.md. The last good catalog is kept
 * on the phone, so the Store works offline and a set taken off the server stays usable.
 *
 * Only https://ramachess.com/ URLs are ever fetched. Every file in a zip is checked (allowed name,
 * size, .glb starts with "glTF", sha256 of the zip when the catalog gives one) before the set is
 * installed; a half-finished download never replaces a working set.
 */
object Sets3d {
    const val CATALOG_URL = "https://ramachess.com/app/sets3d.json"
    private const val ALLOWED_PREFIX = "https://ramachess.com/"
    private const val MAX_ZIP_BYTES = 300L * 1024 * 1024   // owner oct26: full-detail sets, each user downloads only what he wants
    private const val MAX_ENTRY_BYTES = 200L * 1024 * 1024

    /**
     * The default sets (owner nov06: "Maple and Walnut, Marble is default"): free for everyone whatever an older
     * cached catalog says, and Maple and Walnut downloads by itself, so a 3D board is always there.
     */
    const val DEFAULT_SET = "s3d_126"          // Maple and Walnut
    const val MARBLE_SET = "s3d_273"           // Marble Frame
    val DEFAULT_SETS = setOf(DEFAULT_SET, MARBLE_SET)

    /** The 12 pieces + the board: a set is installed only when all of these are present and glTF. */
    val REQUIRED: List<String> = listOf("king", "queen", "rook", "bishop", "knight", "pawn")
        .flatMap { listOf("${it}_white", "${it}_black") } + "board"

    data class Set3d(
        val id: String,
        val name: String,
        /** The model's own title, for the credits. */
        val title: String,
        val author: String,
        val authorUrl: String,
        val modelUrl: String,
        val license: String,
        val licenseUrl: String,
        val modified: String,
        val thumb: String,
        val zip: String,
        val sizeMb: Double,
        val sha256: String,
        val coins: Int,
        /** "" = coins, "pro" = Pro or Max, "max" = Max only. */
        val tier: String,
        val shopItem: String,
        val version: Int,
    ) {
        val free: Boolean get() = coins <= 0 && tier.isBlank()
    }

    /** Layout of a set on our board (set.json inside the zip, written by tools/sets3d/build-sets3d.js). */
    data class Layout(val unitsPerSquare: Float, val boardYaw: Float, val heights: Map<String, Float>)

    /** One installed set on disk, handed to the 3D board. */
    class SetFiles(val id: String, val dir: File, val version: Int) {
        fun load(key: String): ByteArray? =
            File(dir, "$key.glb").takeIf { it.isFile && it.length() > 0 }?.let { runCatching { it.readBytes() }.getOrNull() }

        val layout: Layout? by lazy {
            runCatching {
                val j = JSONObject(File(dir, "set.json").readText())
                val h = j.optJSONObject("heights")
                Layout(
                    unitsPerSquare = j.optDouble("unitsPerSquare", 0.0).toFloat().takeIf { it > 0f && it.isFinite() } ?: 0f,
                    boardYaw = j.optDouble("boardYaw", 0.0).toFloat(),
                    heights = h?.keys()?.asSequence()?.associateWith { h.optDouble(it, 0.0).toFloat() } ?: emptyMap(),
                )
            }.getOrNull()
        }
    }

    var catalog by mutableStateOf<List<Set3d>>(emptyList()); private set
    var loading by mutableStateOf(false); private set
    var lastError by mutableStateOf<String?>(null); private set
    /** id -> 0..1 while that set downloads (a negative value = size unknown yet). */
    val progress = mutableStateMapOf<String, Float>()
    /** id -> the last download / install error, shown on its card. */
    val errors = mutableStateMapOf<String, String>()
    /** Bumped whenever a set is installed or deleted, so composables re-check the disk. */
    var installedRev by mutableStateOf(0); private set
    /** A coins purchase in flight (button spinner). */
    var buying by mutableStateOf<String?>(null); private set

    private var app: Context? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val http by lazy {
        OkHttpClient.Builder()
            .certificatePinner(NetSecurity.pinner)
            // Who is asking: the server will hand a paid set's zip only to its owner (security review nov06). Only ramachess.com is ever fetched here.
            .addInterceptor(com.ramachess.app.data.remote.AuthInterceptor)
            .connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(false).followSslRedirects(false)     // a redirect could leave ramachess.com
            .build()
    }

    private fun root(): File? = app?.let { File(it.filesDir, "sets3d") }
    fun dir(id: String): File? = if (validId(id)) root()?.let { File(it, id) } else null

    fun init(context: Context) {
        app = context.applicationContext
        runCatching { File(root(), "catalog.json").takeIf { it.isFile }?.readText()?.let { catalog = parse(it) } }
        // The default set on its own (nov06), well after the start so it never slows it: on Wi-Fi only here;
        // the 3D screens ([refreshAsync]) fetch it on any network.
        scope.launch {
            kotlinx.coroutines.delay(20_000)
            if (!installed(DEFAULT_SET)) { refresh(); ensureDefault(anyNetwork = false) }
        }
    }

    private var autoTried = false
    private fun prefs() = app?.getSharedPreferences("sets3d", Context.MODE_PRIVATE)
    private fun defaultDeleted() = prefs()?.getBoolean("default_deleted", false) == true

    /**
     * Maple and Walnut on the phone (owner nov06: "always available"): downloads it once per app run when it is not
     * there yet. [anyNetwork] false = only on an unmetered network (Wi-Fi), for the start-up try.
     */
    fun ensureDefault(anyNetwork: Boolean) {
        if (installed(DEFAULT_SET) || downloading(DEFAULT_SET) || find(DEFAULT_SET) == null) return
        if (autoTried && errors[DEFAULT_SET] != null) return
        if (defaultDeleted()) return     // he deleted it himself (Storage): not downloaded again behind his back
        if (!anyNetwork) {
            val cm = app?.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager ?: return
            if (cm.activeNetwork == null || cm.isActiveNetworkMetered) return
        }
        autoTried = true
        download(DEFAULT_SET)
    }

    /**
     * The player asked for 3D and has no set on the phone yet (nov06): fetch the free Maple and Walnut now (even if he
     * deleted it once - this is his own tap) and switch 3D on, so the board turns 3D by itself when it lands.
     * True = it is coming; false = no catalogue entry (no network yet).
     */
    fun getDefaultNow(): Boolean {
        if (find(DEFAULT_SET) == null) { scope.launch { refresh(); if (find(DEFAULT_SET) != null) getDefaultNow() }; return false }
        prefs()?.edit()?.putBoolean("default_deleted", false)?.apply()
        AppSettings.updatePieces3dSet(DEFAULT_SET)
        AppSettings.updatePieces3dEnabled(true)
        if (!installed(DEFAULT_SET) && !downloading(DEFAULT_SET)) download(DEFAULT_SET)
        return true
    }

    fun find(id: String): Set3d? = catalog.firstOrNull { it.id == id }

    // ── ownership ─────────────────────────────────────────────────────────────────────────────────

    /**
     * May this account use the set? Free sets (0 coins, no tier) are everyone's; a grant from an offer,
     * a gift or a coins purchase ([Offers.has] "sets3d"); a "pro" set opens with Pro or Max, a "max" set
     * with Max. A set no longer in the catalog stays usable once it is on the phone.
     */
    fun owned(id: String): Boolean {
        if (id in DEFAULT_SETS) return true
        if (Offers.has("sets3d", id)) return true
        val s = find(id) ?: return installed(id)
        if (s.free) return true
        // owner nov06 (replaces nov05 "Max has every set"): every plan buys 3D sets with coins, Max and Lifetime too. The
        // server sells them to Max since nov06 (gifts_set3d_only in ~/_giftslib.php). Only a set the catalog itself marks with
        // a tier opens with a plan; none does today.
        return when (s.tier) {
            "pro" -> SessionManager.isPro || SessionManager.isMax
            "max" -> SessionManager.isMax
            else -> false
        }
    }

    /** All 13 models are on the phone (and were checked when they were unpacked). */
    fun installed(id: String): Boolean = diskState(id).first

    fun installedVersion(id: String): Int = diskState(id).second

    /**
     * (installed, version) per set, cached: every board in the app asks on each recomposition, and the
     * disk only changes through [download] / [delete], which bump [installedRev] and clear this.
     */
    private val diskCache = jcompat.util.concurrent.ConcurrentHashMap<String, Pair<Boolean, Int>>()
    private fun diskState(id: String): Pair<Boolean, Int> = diskCache.getOrPut(id) {
        val d = dir(id) ?: return@getOrPut false to 0
        val marker = File(d, "installed.json")
        val ok = marker.isFile && REQUIRED.all { File(d, "$it.glb").isFile }
        ok to (if (ok) runCatching { JSONObject(marker.readText()).optInt("version", 0) }.getOrDefault(0) else 0)
    }
    private fun diskChanged() { diskCache.clear(); installedRev++ }

    /** The server has a newer version of an installed set. */
    fun updateAvailable(id: String): Boolean = installed(id) && (find(id)?.version ?: 0) > installedVersion(id)

    fun usable(id: String): Boolean = id.isNotBlank() && installed(id) && owned(id)

    /** Installed sets this account may use, in catalog order (then any not in the catalog). */
    fun usableIds(): List<String> {
        val onDisk = root()?.listFiles()?.filter { it.isDirectory && validId(it.name) }?.map { it.name } ?: emptyList()
        val ordered = catalog.map { it.id }.filter { it in onDisk } + onDisk.filter { id -> catalog.none { it.id == id } }.sorted()
        return ordered.filter { usable(it) }
    }

    /** The set the 3D board should draw right now, or null (= draw 2D). */
    fun activeFiles(): SetFiles? {
        installedRev     // read so a composable calling this re-runs after install / delete
        // The chosen set, else a default one, else any set this account may use (nov06: a set that stopped being
        // usable - say it got a coin price - no longer turns the 3D board off; the board just shows another set).
        val id = AppSettings.pieces3dSetId.takeIf { usable(it) }
            ?: DEFAULT_SETS.firstOrNull { usable(it) }
            ?: usableIds().firstOrNull()
            ?: return null
        return SetFiles(id, dir(id) ?: return null, installedVersion(id))
    }

    // ── catalog ───────────────────────────────────────────────────────────────────────────────────

    /** Fetch the catalog; then make sure the default set is on the phone (nov06, any network: a 3D screen is open). */
    fun refreshAsync() { if (!loading) scope.launch { refresh(); ensureDefault(anyNetwork = true) } }

    suspend fun refresh() = withContext(Dispatchers.IO) {
        loading = true
        try {
            val body = http.newCall(Request.Builder().url(CATALOG_URL).build()).execute().use { r ->
                if (!r.isSuccessful) throw IllegalStateException("HTTP ${r.code}")
                r.body?.string() ?: throw IllegalStateException("empty")
            }
            val list = parse(body)
            catalog = list
            lastError = null
            root()?.let { it.mkdirs(); File(it, "catalog.json").writeText(body) }
        } catch (t: Throwable) {
            lastError = t.message ?: "error"
            DiagLog.log("Sets3d", "catalog failed: ${t.message}")
        } finally {
            loading = false
        }
    }

    private fun validId(id: String) = Regex("^[a-z0-9_]{1,40}$").matches(id)
    private fun allowed(url: String) = url.startsWith(ALLOWED_PREFIX) && !url.contains("..")

    private fun parse(text: String): List<Set3d> {
        val arr = JSONObject(text).optJSONArray("sets") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id")
            val zip = o.optString("zip")
            if (!validId(id) || !allowed(zip)) return@mapNotNull null
            // iOS port: the iPhone offers only its chosen sets (platform/Sets3dPlatform.ios.kt); null = all.
            if (com.ramachess.platform.platformSets3dAllowed()?.contains(id) == false) return@mapNotNull null
            Set3d(
                id = id,
                name = o.optString("name").ifBlank { id },
                title = o.optString("title").ifBlank { o.optString("name") },
                author = o.optString("author"),
                authorUrl = o.optString("author_url"),
                modelUrl = o.optString("model_url"),
                license = o.optString("license", "CC BY 4.0"),
                licenseUrl = o.optString("license_url", "https://creativecommons.org/licenses/by/4.0/"),
                modified = o.optString("modified", "split into pieces, simplified"),
                thumb = o.optString("thumb").takeIf { allowed(it) } ?: "",
                zip = zip,
                sizeMb = o.optDouble("size_mb", 0.0),
                sha256 = o.optString("sha256").lowercase().takeIf { Regex("^[0-9a-f]{64}$").matches(it) } ?: "",
                coins = o.optInt("coins", 0).coerceAtLeast(0),
                tier = o.optString("tier").lowercase().takeIf { it == "pro" || it == "max" } ?: "",
                shopItem = o.optString("shop_item").ifBlank { "sets3d_${id.removePrefix("s3d_")}" },
                version = o.optInt("version", 1),
            )
        }
    }

    // ── download / install / delete ───────────────────────────────────────────────────────────────

    fun downloading(id: String): Boolean = progress.containsKey(id)

    /** Download, check and install a set. Does nothing if it is not owned or already downloading. */
    fun download(id: String) {
        val s = find(id) ?: return
        if (!owned(id) || downloading(id)) return
        errors.remove(id)
        progress[id] = 0f
        scope.launch {
            try {
                install(s)
                diskChanged()
                if (id == DEFAULT_SET) prefs()?.edit()?.remove("default_deleted")?.apply()
                // The first set someone downloads becomes the board's set.
                if (AppSettings.pieces3dSetId.isBlank() || !usable(AppSettings.pieces3dSetId)) AppSettings.updatePieces3dSet(id)
            } catch (t: Throwable) {
                errors[id] = t.message ?: "error"
                DiagLog.log("Sets3d", "install $id failed: ${t.message}")
            } finally {
                progress.remove(id)
            }
        }
    }

    private fun install(s: Set3d) {
        val root = root() ?: throw IllegalStateException("not ready")
        root.mkdirs()
        val tmpZip = File(root, ".dl_${s.id}.zip")
        val tmpDir = File(root, ".new_${s.id}")
        tmpZip.delete(); tmpDir.deleteRecursively()
        try {
            // 1. the zip, with progress
            val md = MessageDigest.getInstance("SHA-256")
            http.newCall(Request.Builder().url(s.zip).build()).execute().use { r ->
                if (!r.isSuccessful) throw IllegalStateException("HTTP ${r.code}")
                if (r.request.url.host != "ramachess.com") throw IllegalStateException("wrong host")
                val body = r.body ?: throw IllegalStateException("empty")
                val total = body.contentLength().takeIf { it > 0 } ?: (s.sizeMb * 1048576).toLong()
                if (total > MAX_ZIP_BYTES) throw IllegalStateException("too big")
                var done = 0L
                body.byteStream().use { input ->
                    tmpZip.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            done += n
                            if (done > MAX_ZIP_BYTES) throw IllegalStateException("too big")
                            out.write(buf, 0, n)
                            md.update(buf, 0, n)
                            progress[s.id] = if (total > 0) (done.toFloat() / total).coerceIn(0f, 0.97f) else -1f
                        }
                    }
                }
            }
            if (s.sha256.isNotBlank()) {
                val got = md.digest().joinToString("") { "%02x".format(it) }
                if (got != s.sha256) throw IllegalStateException("checksum mismatch")
            }

            // 2. unpack: flat names only, known kinds only, bounded sizes (no zip-slip, no zip bomb)
            tmpDir.mkdirs()
            val nameOk = Regex("^[a-z0-9_]{1,40}\\.(glb|json|txt)$")
            ZipInputStream(tmpZip.inputStream().buffered()).use { zin ->
                while (true) {
                    val e = zin.nextEntry ?: break
                    if (e.isDirectory || !nameOk.matches(e.name)) { zin.closeEntry(); continue }
                    var size = 0L
                    File(tmpDir, e.name).outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = zin.read(buf)
                            if (n < 0) break
                            size += n
                            if (size > MAX_ENTRY_BYTES) throw IllegalStateException("file too big")
                            out.write(buf, 0, n)
                        }
                    }
                    zin.closeEntry()
                }
            }

            // 3. every model must be there and be a real binary glTF
            for (k in REQUIRED) {
                val f = File(tmpDir, "$k.glb")
                if (!f.isFile) throw IllegalStateException("missing $k")
            }
            tmpDir.listFiles { f -> f.name.endsWith(".glb") }?.forEach { f ->
                val head = ByteArray(4)
                val n = f.inputStream().use { it.read(head) }
                if (n != 4 || String(head, Charsets.US_ASCII) != "glTF") throw IllegalStateException("bad model ${f.name}")
            }
            File(tmpDir, "installed.json").writeText(JSONObject().put("id", s.id).put("version", s.version).toString())

            // 4. swap in: the old copy goes only once the new one is complete
            val final = File(root, s.id)
            final.deleteRecursively()
            if (!tmpDir.renameTo(final)) throw IllegalStateException("could not save")
            progress[s.id] = 1f
        } finally {
            tmpZip.delete()
            tmpDir.deleteRecursively()
        }
    }

    /** Remove a downloaded set. If the board was using it, the board goes to another set or back to 2D. */
    fun delete(id: String) {
        if (downloading(id)) return
        dir(id)?.deleteRecursively()
        errors.remove(id)
        if (id == DEFAULT_SET) prefs()?.edit()?.putBoolean("default_deleted", true)?.apply()
        diskChanged()
        if (AppSettings.pieces3dSetId == id) {
            val other = usableIds().firstOrNull()
            AppSettings.updatePieces3dSet(other ?: "")
            if (other == null) AppSettings.updatePieces3dEnabled(false)
        }
    }

    /** Use this set on the 3D board (and switch the board to 3D). */
    fun use(id: String) {
        if (!usable(id)) return
        AppSettings.updatePieces3dSet(id)
        AppSettings.updatePieces3dEnabled(true)
    }

    // ── buying with coins ─────────────────────────────────────────────────────────────────────────

    /**
     * Buy a coins set through the Gifts shop (item [Set3d.shopItem]). The server answers with a grant
     * effect, which makes Offers refresh, after which [owned] is true. [done] gets (ok, message).
     */
    fun buyWithCoins(id: String, done: (Boolean, String) -> Unit) {
        val s = find(id) ?: return
        if (buying != null) return
        buying = id
        scope.launch {
            // buyNow = buy and use at once (nov03), so the set is owned right away - no claim step.
            val r: Pair<Boolean, String>? = null   // Rama Chess Analyser: no coins shop
            Unit
            buying = null
            withContext(Dispatchers.Main) {
                done(false, r?.second ?: "Not available in Rama Chess Analyser.")
            }
        }
    }
}
