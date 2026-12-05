package com.ramachess.app.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.ramachess.app.engine.EngineSpec
import com.ramachess.app.engine.EngineStore
import com.ramachess.app.i18n.t
import com.ramachess.app.ui.components.IosNavBar
import com.ramachess.app.ui.theme.*

/**
 * The engines the Analyser runs at the same time (owner, oct22): each one is a panel under the
 * board with its own play/stop and minus. Free = up to [FREE_MAX] engines at once, Premium = no limit.
 * The first one is the main engine: it drives the eval bar, the arrows and Thinking.
 */
object AnalyseEngines {
    const val FREE_MAX = 2
    private const val PREFS = "rama_engines"
    val ids = mutableStateListOf<String>()
    private var loaded = false

    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        moveSec = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("moveSec", 1).coerceIn(1, 10)
        val saved = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("list", "sf19") ?: "sf19"
        ids.clear()
        saved.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct().forEach { id ->
            if (id == "sf19" || EngineStore.isInstalled(ctx, id)) ids += id
        }
        limit()?.let { lim -> if (ids.size > lim) { val keep = ids.take(lim); ids.clear(); ids += keep } }
    }

    /**
     * "list" = what the user has, in his order. Engines the plan hides live in their own keys (see [enforcePlan]). An engine
     * whose brain is not on the phone right now (fetched again, changed by an update) keeps its place here and only stays out
     * of [ids], so it comes back by itself. [dropped] = the one the user just took off.
     */
    private fun save(ctx: Context, dropped: String? = null) {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val list = ids.toMutableList()
        csv(p.getString("list", "")).forEachIndexed { i, id ->
            if (id != dropped && id !in ids && id != "sf19" && !EngineStore.isInstalled(ctx, id)) list.add(i.coerceAtMost(list.size), id)
        }
        p.edit().putString("list", list.joinToString(",")).apply()
    }

    private fun csv(s: String?): List<String> = (s ?: "").split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    /**
     * The list as this plan allows it, asked again when the plan changes (a plan that ended must not keep its engines).
     * What the plan hides is kept apart: "hidden_locked" comes back when its lock opens, "hidden_over" (with "hidden_limit",
     * the limit when it was hidden) only when the limit gets wider. So the engines return with the plan or a gift, and a slot
     * the user freed himself never refills. An older "list" that still holds hidden engines is sorted out here the first time.
     */
    fun enforcePlan(ctx: Context) {
        load(ctx)
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        fun usable(id: String) = id == "sf19" || EngineStore.isInstalled(ctx, id)
        fun locked(id: String) = com.ramachess.app.data.EnginePlan.engineLocked(id)
        val lim = limit()
        val raw = csv(p.getString("list", "sf19"))
        val now = raw.filter { usable(it) }.toMutableList()
        val hidLocked = csv(p.getString("hidden_locked", "")).filter { it !in raw }
        val hidOver = csv(p.getString("hidden_over", "")).filter { it !in raw && it !in hidLocked }
        val overLimit = p.getInt("hidden_limit", 0)

        // what this plan does not allow leaves the list
        val newlyLocked = now.filter { locked(it) }
        now.removeAll(newlyLocked)
        val newlyOver = if (lim != null) now.drop(lim) else emptyList()
        now.removeAll(newlyOver)
        // The saved order stays the base (a hidden engine keeps its place, so the main engine is the same after a renewal):
        // the listed engines take the listed slots in the user's current order, a new one goes to the end.
        val savedOrder = csv(p.getString("hidden_order", ""))
        val listedInOrder = raw.filter { it in savedOrder }.iterator()
        val order = savedOrder.map { if (it in raw) listedInOrder.next() else it } + raw.filter { it !in savedOrder }

        // what comes back: a lock that opened, or a wider limit - at its old place, while there is room (and once its brain is on the phone)
        val wider = lim == null || lim > overLimit
        val back = hidLocked.filter { !locked(it) && usable(it) } + (if (wider) hidOver.filter { !locked(it) && usable(it) } else emptyList())
        val noRoom = mutableListOf<String>()
        back.forEach { id ->
            if (lim != null && now.size >= lim) noRoom += id
            else {
                val i = order.indexOf(id)
                now.add(if (i < 0) now.size else now.count { order.indexOf(it) in 0 until i }, id)
            }
        }
        val stillLocked = (hidLocked.filter { locked(it) || !usable(it) } + newlyLocked).distinct()
        val stillOver = (hidOver.filter { it !in back } + noRoom + newlyOver).distinct()
        if (now.isEmpty() && raw.isNotEmpty()) now += "sf19"

        // An engine that fails the install check only stays out of [ids]: the saved list keeps it at its place.
        val kept = now.toMutableList()
        raw.forEachIndexed { i, id -> if (!usable(id)) kept.add(i.coerceAtMost(kept.size), id) }
        p.edit().putString("list", kept.joinToString(","))
            .putString("hidden_locked", stillLocked.joinToString(","))
            .putString("hidden_over", stillOver.joinToString(","))
            .putInt("hidden_limit", lim ?: overLimit)
            .putString("hidden_order", order.joinToString(","))
            .apply()

        if (now == ids.toList()) return
        (ids.toList() - now.toSet()).forEach { com.ramachess.app.engine.StockfishEngine.releaseEngine(it) }
        ids.clear(); ids += now
    }

    fun premium(): Boolean = com.ramachess.app.data.SessionManager.isPremium
    /** Engines at once on this plan (free 2 · Pro 8 · Max no limit, oct22); null = no limit. */
    fun limit(): Int? = com.ramachess.app.data.PlanCaps.enginesAtOnce()

    /** How long an engine that "plays this side" thinks per move, 1-10 s (Analyser settings, owner oct22). */
    var moveSec by mutableIntStateOf(1); private set      // owner oct22: 1 s by default
    fun setMoveSec(ctx: Context, v: Int) {
        moveSec = v.coerceIn(1, 10)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("moveSec", moveSec).apply()
    }
    val primary: String get() = ids.firstOrNull() ?: ""
    fun canAddMore(): Boolean = limit().let { it == null || ids.size < it }

    /** Adds [id]; false = the free limit is reached or it is a Premium engine. */
    fun add(ctx: Context, id: String): Boolean {
        load(ctx)
        if (id in ids) return true
        if (com.ramachess.app.data.EnginePlan.engineLocked(id)) return false
        if (!canAddMore()) return false
        ids += id; save(ctx); return true
    }

    fun remove(ctx: Context, id: String) {
        ids.remove(id); save(ctx, dropped = id)
        // taken off or deleted by the user: it does not come back later from the hidden keys either
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        p.edit().putString("hidden_locked", (csv(p.getString("hidden_locked", "")) - id).joinToString(","))
            .putString("hidden_over", (csv(p.getString("hidden_over", "")) - id).joinToString(",")).apply()
    }

    /** Moves the engine at [from] to [to] (long-press drag on its card). The one on top is the main engine. */
    fun move(ctx: Context, from: Int, to: Int) {
        if (from !in ids.indices || to !in ids.indices || from == to) return
        val id = ids.removeAt(from); ids.add(to, id); save(ctx)
    }

    /** The id that really runs: "sf19" is the built-in Lite until Stockfish 19's brain is downloaded. */
    fun runs(ctx: Context, id: String): String = if (id == "sf19" && !EngineStore.isInstalled(ctx, "sf19")) "sf19lite" else id
    fun name(ctx: Context, id: String): String = EngineStore.spec(runs(ctx, id))?.name ?: id

    /** Installed engines that could be added (one that would run the same program as a listed one is left out). */
    fun addable(ctx: Context): List<EngineSpec> {
        val running = ids.map { runs(ctx, it) }.toSet()
        return EngineStore.installed(ctx).filter { it.id !in running && runs(ctx, it.id) !in running }
    }
}

private val FEMALE_RING = Color(0xFFE0479E)
private val MALE_RING = Color(0xFF2F7BFF)

/**
 * ENGINES (owner, oct22): every engine on one line - name, estimated strength, size, Download or
 * Delete - with the storage card on top showing which engine takes the most space. Stockfish 19 Lite is
 * built in and Stockfish 19 is the default once downloaded: neither can be deleted.
 */
@Composable
fun EnginesScreen(navController: NavController) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { AnalyseEngines.load(context) }
    val version by EngineStore.version.collectAsState()
    val progress by EngineStore.progress.collectAsState()
    var askDelete by remember { mutableStateOf<EngineSpec?>(null) }
    var info by remember { mutableStateOf<EngineSpec?>(null) }

    Column(Modifier.fillMaxSize().background(RamaWhite)) {
        IosNavBar(t("Engines"), onBack = { navController.popBackStack() })
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // nov14 audit #27: iPhone - one engine inside the app, nothing downloaded: the storage card would read "0 B used"
            if (!EngineStore.onlyEngine) item(key = "storage") { StorageCard(context, version) }
            items(EngineStore.ALL, key = { it.id }) { s ->
                EngineRow(context, s, version, progress[s.id], onDelete = { askDelete = s }, onOpen = { info = s }, analyseToggle = true)
            }
            item(key = "gpl") {
                // dec03 Analyser: Stockfish 19 (GPL-3.0) inside; this whole app is open source (GPL-3.0)
                Text(if (EngineStore.onlyEngine) t("Stockfish 19 is open-source software by the Stockfish developers under the GPL-3.0 licence. This app is open source too. Source code: ramachess.com/analyser-source")
                    else t("All engines are open-source programs by their authors (GPL, AGPL or MIT licence) - their code is public. Some are free in Rama Chess, others come with a plan. Source code: ramachess.com/engines"),
                    color = IosLabelSecondary, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }

    info?.let { s -> EngineInfoDialog(context, s, version, progress[s.id], onDelete = { info = null; askDelete = s }, onDismiss = { info = null }) }

    askDelete?.let { s ->
        AlertDialog(
            onDismissRequest = { askDelete = null },
            title = { Text(t("Delete {0}?", s.name)) },
            text = { Text(t("This frees {0}. You can download it again any time.", EngineStore.formatBytes(EngineStore.sizeOf(s))) +
                if (s.id == "sf19") " " + t("Until then, all bots and the Analyser use Stockfish 19 Lite.") else "") },
            confirmButton = { TextButton(onClick = {
                EngineStore.delete(context, s)
                // sf19 stays listed and runs as Lite from now on (runs()), unless Lite is already listed: then it would be there twice.
                if (s.id != "sf19" || "sf19lite" in AnalyseEngines.ids) AnalyseEngines.remove(context, s.id)
                com.ramachess.app.engine.StockfishEngine.releaseEngine(s.id)
                askDelete = null
            }) { Text(t("Delete"), color = RamaRed) } },
            dismissButton = { TextButton(onClick = { askDelete = null }) { Text(t("Cancel")) } },
        )
    }
}

@Composable
private fun StorageCard(ctx: Context, version: Int) {
    // Only what is really on the phone for engines: built-in engines and downloaded brains.
    val sizes = remember(version) { EngineStore.ALL.filter { EngineStore.isInstalled(ctx, it) }
        .map { it to EngineStore.usedBytes(ctx, it) }.filter { it.second > 0 }.sortedByDescending { it.second } }
    val total = sizes.sumOf { it.second }
    val free = remember(version) { EngineStore.freeBytes(ctx) }
    val palette = listOf(Color(0xFF2F7BFF), Color(0xFFFF9500), Color(0xFF00B8D9), Color(0xFFE0479E), Color(0xFF34C759),
        Color(0xFFAF52DE), Color(0xFFFF3B30), Color(0xFF8E8E93))
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(IosCard).border(1.dp, IosSeparator, shape).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Storage, null, tint = RamaGreenAccent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text(t("Storage"), fontWeight = FontWeight.Bold, color = RamaDark, fontSize = 17.sp, modifier = Modifier.weight(1f))
            Text(t("{0} used · {1} free", EngineStore.formatBytes(total), EngineStore.formatBytes(free)), color = IosLabelSecondary, fontSize = 13.sp)
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)).background(IosFill)) {
            sizes.forEachIndexed { i, (_, b) ->
                if (total > 0) Box(Modifier.fillMaxHeight().weight((b.toFloat() / total).coerceAtLeast(0.01f)).background(palette[i % palette.size]))
            }
        }
        Spacer(Modifier.height(10.dp))
        sizes.forEachIndexed { i, (s, b) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(palette[i % palette.size]))
                Spacer(Modifier.width(8.dp))
                Text(s.name, color = RamaDark, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(EngineStore.formatBytes(b), color = IosLabelSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/**
 * One engine on one line (owner, oct22): picture, name, estimated Elo, size, then Download / Delete
 * (or "Default" / "Built in" for the ones that stay). A progress bar runs under it while downloading.
 * Also used on the Play setup page for the engine being played ([title] replaces the name there).
 */
@Composable
fun EngineRow(ctx: Context, s: EngineSpec, version: Int, prog: Float?, title: String? = null, onDelete: () -> Unit,
              onOpen: (() -> Unit)? = null, analyseToggle: Boolean = false) {
    val installed = remember(version, s.id) { EngineStore.isInstalled(ctx, s) }
    val downloading = prog != null && prog >= 0f
    val shape = RoundedCornerShape(14.dp)
    val ring = if (s.female) FEMALE_RING else MALE_RING
    Column(Modifier.fillMaxWidth().clip(shape).background(IosCard).border(1.dp, IosSeparator, shape)
        .then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier).padding(horizontal = 10.dp, vertical = 9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EngineAvatar(s, 34.dp, ring)
            Spacer(Modifier.width(8.dp))
            // Two lines so the name is never covered (owner, oct22): the name, then "3650 Elo · 98.5 MB · Default".
            Column(Modifier.weight(1f).padding(end = 6.dp)) {
                Text(title ?: s.name, fontWeight = FontWeight.Bold, color = RamaDark, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // nov14 audit #27: iPhone - the engine is linked into the app, no file to measure ("0 B"): no size there
                    Text("${s.elo} Elo" + (if (EngineStore.onlyEngine) "" else " · " + EngineStore.formatBytes(if (EngineStore.builtIn(s)) EngineStore.programFile(ctx, s).length() else EngineStore.sizeOf(s))),
                        color = IosLabelSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val tag = when { EngineStore.builtIn(s) -> t("Built in"); installed && s.default -> t("Default"); else -> null }
                    if (tag != null) Text(" · $tag", color = RamaGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            // Add it to the Analyser / take it off (owner, oct22), for an engine that is on the phone.
            if (analyseToggle && installed) {
                AnalyseToggle(ctx, s)
                Spacer(Modifier.width(6.dp))
            }
            when {
                EngineStore.builtIn(s) -> {}
                // Stockfish 19: "Default" while it is on the phone, and it can be deleted (all bots fall back to Lite).
                installed && s.default -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, RamaRed.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .clickable(onClick = onDelete), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.DeleteOutline, t("Delete"), tint = RamaRed, modifier = Modifier.size(18.dp))
                    }
                }
                installed -> Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, RamaRed.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                    .clickable(onClick = onDelete), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.DeleteOutline, t("Delete"), tint = RamaRed, modifier = Modifier.size(18.dp))
                }
                // Premium engine + free user: no download, a gold Premium button instead (owner, oct22).
                // Pro (oct22): Pro opens some premium engines; the rest say "Max" and offer Max.
                com.ramachess.app.data.EnginePlan.engineLocked(s.id) -> {
                    var up by remember { mutableStateOf(false) }
                    Row(Modifier.heightIn(min = 36.dp).clip(RoundedCornerShape(10.dp)).background(PremiumGold.copy(alpha = 0.18f))
                        .border(1.dp, PremiumGold.copy(alpha = 0.6f), RoundedCornerShape(10.dp)).clickable { up = true }.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Lock, null, tint = PremiumGold, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp))
                        Text(com.ramachess.app.data.EnginePlan.lockWord(s.id), color = PremiumGold, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (up) com.ramachess.app.ui.components.UpgradeDialog(feature = s.name, onDismiss = { up = false },
                        suggest = com.ramachess.app.data.EnginePlan.suggest(s.id))
                }
                else -> Button(onClick = { EngineStore.dismissError(s.id); EngineStore.download(ctx, s) }, enabled = !downloading,
                    shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = RamaGreen, contentColor = Color.White),
                    modifier = Modifier.heightIn(min = 36.dp), contentPadding = PaddingValues(horizontal = 10.dp)) {
                    Icon(Icons.Filled.CloudDownload, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp))
                    Text(if (downloading) "${((prog ?: 0f) * 100).toInt()}%" else t("Download"), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (downloading) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(progress = { prog ?: 0f }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                color = RamaGreen, trackColor = IosFill)
        } else if (prog != null) {
            // nov06: say WHY (no internet / blocked / too little space); a half download goes on from where it stopped
            val why = EngineStore.errors.collectAsState().value[s.id]
            Text(t("Download failed. Check the internet and the free space, then try again.") + (why?.let { "\n" + t(it) } ?: ""),
                color = RamaRed, fontSize = 12.sp,
                modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun Pill(text: String, color: Color) {
    Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = 0.12f)).padding(horizontal = 8.dp, vertical = 4.dp))
}


/**
 * OPEN-SOURCE ENGINES (owner, oct22): every engine in the app, who made it and its licence, with a
 * thank-you to the creators. Opened from Settings (beside the Account icon in the Profile).
 */
@Composable
fun EngineCreditsScreen(navController: NavController) {
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    Column(Modifier.fillMaxSize().background(RamaWhite)) {
        IosNavBar(t("Open-source engines"), onBack = { navController.popBackStack() })
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "intro") {
                // dec03 Analyser: the engines inside, each under its own open licence; the app's source is public (GPL-3.0)
                Text(if (EngineStore.onlyEngine) t("Stockfish 19, the chess engine in Rama Chess Analyser, is open-source software by the Stockfish developers under the GPL-3.0 licence - its code is public. This app is open source under the same licence, so its full source code is public too: ramachess.com/analyser-source. Thank you to the Stockfish developers.")
                    else t("Every chess engine in Rama Chess is open-source software - its code is public. Each one is the work of its creators, who share it with the world under an open licence (GPL-3.0 or MIT). We use them under those licences, with credit to the people who made them. Where we changed a program so it runs on phones and loads its brain file, the change and the full source code are public. Thank you to every author below."),
                    color = RamaDark, fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.padding(vertical = 6.dp))
            }
            // nov14 audit #27: iPhone has no Fairy-Stockfish (onlyEngine, not singleEngine: Windows keeps the credit)
            val credits = EngineStore.ALL.map { Triple(it.name, it.author, it.licence) to it.source } + (if (EngineStore.onlyEngine) emptyList<Pair<Triple<String, String, String>, String>>() else
                listOf(Triple("Fairy-Stockfish (chess variants)", "Fabian Fichter and the Stockfish developers", "GPL-3.0") to "https://github.com/fairy-stockfish/Fairy-Stockfish"))
            items(credits, key = { it.first.first }) { (info, src) ->
                val (name, author, licence) = info
                val shape = RoundedCornerShape(14.dp)
                Column(Modifier.fillMaxWidth().clip(shape).background(IosCard).border(1.dp, IosSeparator, shape).padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(name, fontWeight = FontWeight.Bold, color = RamaDark, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        Pill(licence, RamaGreen)
                    }
                    Text(t("Created by {0}", author), color = IosLabelSecondary, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
                }
            }
            // The 2D piece sets' artists (owner dec05: only commercial-safe sets, as in Rama Chess; CC BY needs credit).
            item(key = "pieces2d") {
                val shape = RoundedCornerShape(14.dp)
                Column(Modifier.fillMaxWidth().padding(top = 6.dp).clip(shape).background(IosCard).border(1.dp, IosSeparator, shape).padding(12.dp)) {
                    Text(t("2D piece sets"), fontWeight = FontWeight.Bold, color = RamaDark, fontSize = 15.sp)
                    com.ramachess.app.ui.theme.PieceSets.credits.forEach { c ->
                        Text("${c.set}: ${c.author} · ${c.license}", color = IosLabelSecondary, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            // The sounds (owner dec05: credits for the sounds too; the same files as Rama Chess).
            item(key = "sounds") {
                val shape = RoundedCornerShape(14.dp)
                Column(Modifier.fillMaxWidth().padding(top = 6.dp).clip(shape).background(IosCard).border(1.dp, IosSeparator, shape).padding(12.dp)) {
                    Text(t("Sounds"), fontWeight = FontWeight.Bold, color = RamaDark, fontSize = 15.sp)
                    com.ramachess.app.ui.theme.PieceSets.soundCredits.forEach { c ->
                        Text("${c.set}: ${c.author} · ${c.license}", color = IosLabelSecondary, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            // The 3D chess sets' artists (owner, oct26: credits under About -> open source).
            item(key = "sets3d") {
                val shape = RoundedCornerShape(14.dp)
                Row(Modifier.fillMaxWidth().padding(top = 6.dp).clip(shape).background(IosCard).border(1.dp, IosSeparator, shape)
                    .clickable { navController.navigate("sets3d_credits") }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t("3D chess sets"), fontWeight = FontWeight.Bold, color = RamaDark, fontSize = 15.sp)
                        Text(t("The artists of every 3D set, CC BY 4.0"), color = IosLabelSecondary, fontSize = 13.sp)
                    }
                    Pill("CC BY 4.0", RamaGreen)
                }
            }
            item(key = "outro") {
                // nov14 audit #27: iPhone - the credits page (Arasan's source + MIT licence), never the engines page that lists Stockfish
                val ios = EngineStore.onlyEngine
                Text(if (ios) t("Arasan's brain file is made by the same author and published with the engine. Its source code and licence are on our website:")
                    else t("The brain files (neural networks) are made by the same authors and published with their engines. The source code of every engine and our changes for phones are on our website:"),
                    color = IosLabelSecondary, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 6.dp))
                Text(if (ios) "ramachess.com/credits" else "ramachess.com/engines", color = RamaGreenAccent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(6.dp)).clickable { runCatching { uri.openUri(if (ios) "https://ramachess.com/credits/" else "https://ramachess.com/engines/") } }.padding(vertical = 2.dp))
            }
        }
    }
}


/** The engine's picture in a ring of [ring]; its initial shows while the picture loads or if it is missing. */
@Composable
fun EngineAvatar(s: EngineSpec, size: androidx.compose.ui.unit.Dp, ring: Color = if (s.female) FEMALE_RING else MALE_RING) {
    Box(Modifier.size(size).clip(CircleShape).background(ring.copy(alpha = 0.14f)).border(1.5.dp, ring, CircleShape), contentAlignment = Alignment.Center) {
        Text(s.name.take(1), fontWeight = FontWeight.Bold, fontSize = (size.value * 0.42f).sp, color = ring)
        coil.compose.AsyncImage(model = s.image, contentDescription = s.name, contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier.fillMaxSize().clip(CircleShape))
    }
}


/** Add to / remove from the Analyser's engines (respects the free limit). */
@Composable
private fun AnalyseToggle(ctx: Context, s: EngineSpec) {
    LaunchedEffect(Unit) { AnalyseEngines.load(ctx) }
    val on = AnalyseEngines.ids.any { AnalyseEngines.runs(ctx, it) == s.id }
    val pill = RoundedCornerShape(10.dp)
    Row(Modifier.heightIn(min = 36.dp).clip(pill)
        .then(if (on) Modifier.border(1.dp, RamaGreen, pill) else Modifier.background(RamaGreen))
        .clickable {
            if (on) AnalyseEngines.ids.filter { AnalyseEngines.runs(ctx, it) == s.id }.forEach { AnalyseEngines.remove(ctx, it); com.ramachess.app.engine.StockfishEngine.releaseEngine(it) }
            else if (!AnalyseEngines.add(ctx, s.id)) android.widget.Toast.makeText(ctx,
                if (com.ramachess.app.data.EnginePlan.engineLocked(s.id)) com.ramachess.app.data.EnginePlan.lockedMessage(s.name, s.id)
                else com.ramachess.app.data.EnginePlan.atOnceMessage(), android.widget.Toast.LENGTH_LONG).show()
        }.padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        val locked = !on && com.ramachess.app.data.EnginePlan.engineLocked(s.id)
        Icon(if (on) Icons.Filled.CheckCircle else if (locked) Icons.Filled.Lock else Icons.Filled.Add, null, tint = if (on) RamaGreen else Color.White, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(3.dp))
        Text(if (on) t("Added") else if (locked) com.ramachess.app.data.EnginePlan.lockWord(s.id) else t("Add"), color = if (on) RamaGreen else Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * An engine's pop-up (owner, oct22): its picture, what it is, who made it, strength, size, licence,
 * Download / Delete, Add to / Remove from the Analyser, and its pages on ramachess.com.
 */
@Composable
fun EngineInfoDialog(ctx: Context, s: EngineSpec, version: Int, prog: Float?, onDelete: () -> Unit, onDismiss: () -> Unit) {
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    val installed = remember(version, s.id) { EngineStore.isInstalled(ctx, s) }
    com.ramachess.app.ui.components.RamaDialog(title = s.name, subtitle = t("{0} Elo · {1}", "${s.elo}", s.licence),
        icon = Icons.Filled.Storage, onDismiss = onDismiss, primary = "Close" to onDismiss, maxWidth = 480.dp) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { EngineAvatar(s, 96.dp) }
        Spacer(Modifier.height(10.dp))
        Text(t(s.about), color = RamaDark, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        // nov14 audit #27: iPhone - "Based on Arasan 26.1 by Jon Dart. An open-source chess engine (MIT).", and no "Built in · 0 B"
        Text(if (EngineStore.onlyEngine) t("{0}. An open-source chess engine ({1}).", s.author, s.licence)
            else t("Created by {0}. An open-source chess engine ({1}).", s.author, s.licence), color = IosLabelSecondary, fontSize = 13.sp, lineHeight = 18.sp)
        Text(when {
            EngineStore.onlyEngine -> t("Built in")
            EngineStore.builtIn(s) && com.ramachess.platform.platformLinksEngines -> t("Built in")
            EngineStore.builtIn(s) -> t("Built in · {0}", EngineStore.formatBytes(EngineStore.programFile(ctx, s).length()))
            installed -> t("Downloaded · {0}", EngineStore.formatBytes(EngineStore.usedBytes(ctx, s)))
            else -> t("Download size {0}", EngineStore.formatBytes(EngineStore.sizeOf(s)))
        }, color = IosLabelSecondary, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!installed && !EngineStore.builtIn(s) && com.ramachess.app.data.EnginePlan.engineLocked(s.id)) {
                var up by remember { mutableStateOf(false) }
                Button(onClick = { up = true }, shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = PremiumGold, contentColor = Color.Black)) {
                    Icon(Icons.Filled.Lock, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text(com.ramachess.app.data.EnginePlan.lockWord(s.id))
                }
                if (up) com.ramachess.app.ui.components.UpgradeDialog(feature = s.name, onDismiss = { up = false },
                    suggest = com.ramachess.app.data.EnginePlan.suggest(s.id))
            } else if (!installed && !EngineStore.builtIn(s)) Button(onClick = { EngineStore.dismissError(s.id); EngineStore.download(ctx, s) },
                enabled = prog == null || prog < 0f, shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RamaGreen, contentColor = Color.White)) {
                Icon(Icons.Filled.CloudDownload, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp))
                Text(if (prog != null && prog >= 0f) "${(prog * 100).toInt()}%" else t("Download"))
            }
            if (installed) AnalyseToggle(ctx, s)
            if (installed && EngineStore.canDelete(s)) TextButton(onClick = onDelete) { Text(t("Delete"), color = RamaRed) }
        }
        if (s.profileUrl != null || s.gamesUrl != null) {
            Spacer(Modifier.height(10.dp))
            s.profileUrl?.let { u -> LinkRow(t("Engine profile on Rama Chess")) { runCatching { uri.openUri(u) } } }
            s.gamesUrl?.let { u -> LinkRow(t("Computer games on Rama Chess")) { runCatching { uri.openUri(u) } } }
        }
    }
}

@Composable
private fun LinkRow(label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(10.dp)).background(IosFill).clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = RamaGreenAccent, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Icon(androidx.compose.material.icons.Icons.Filled.CheckCircle, null, tint = Color.Transparent, modifier = Modifier.size(1.dp))
        Text("›", color = RamaGreenAccent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}
