package com.ramachess.app.ui.screens

import androidx.compose.ui.layout.positionInRoot

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.animation.core.animateFloat

import androidx.compose.ui.input.pointer.pointerInput

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress

import androidx.compose.ui.layout.onSizeChanged

import androidx.compose.ui.zIndex

import androidx.compose.ui.graphics.graphicsLayer

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.ramachess.app.data.AppSettings
import com.ramachess.app.data.Entitlements
import com.ramachess.app.data.PlanCaps
import com.ramachess.app.data.SessionManager
import com.ramachess.app.data.remote.QuotaApi
import com.ramachess.app.engine.*
import com.ramachess.app.navigation.NavRoutes
import com.ramachess.app.ui.components.appTopBarPadding
import com.ramachess.app.ui.components.BoardArrow
import com.ramachess.app.ui.components.AnalyserThink
import com.ramachess.app.ui.components.ChessBoardAuto
import com.ramachess.app.ui.components.UpgradeDialog
import com.ramachess.app.ui.components.bounceClick
import com.ramachess.app.ui.components.ChessBackdrop
import com.ramachess.app.ui.components.ProChip
import com.ramachess.app.ui.components.ProIconTile
import com.ramachess.app.ui.components.ProRow
import com.ramachess.app.ui.components.ProRowDivider
import com.ramachess.app.ui.components.ProSectionLabel
import com.ramachess.app.ui.components.proCard
import com.ramachess.app.ui.components.proGradient
import com.ramachess.app.ui.components.proRim
import com.ramachess.app.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.transform
import kotlin.math.atan
import kotlin.math.roundToInt
import com.ramachess.app.ui.components.RamaDialog
import com.ramachess.app.ui.components.RamaConfirmDialog
import com.ramachess.app.ui.components.RamaDialogButton
import com.ramachess.app.ui.components.RamaDialogDivider
import com.ramachess.app.ui.components.RamaDialogGroup
import com.ramachess.app.ui.components.RamaDialogNote
import com.ramachess.app.ui.components.RamaDialogQuietButton
import com.ramachess.app.ui.components.RamaDialogRow
import com.ramachess.app.ui.components.RamaDialogSection
import com.ramachess.app.ui.components.RamaStepper
import com.ramachess.app.ui.components.isLandscape
import com.ramachess.app.i18n.t
import jcompat.lang.System
import jcompat.lang.Runtime
import jcompat.lang.format
import jcompat.coroutines.IO
import jcompat.lang.toByteArray

internal data class Swatch(val name: String, val arrow: Color, val fill: Color)
internal val ANNOT_SWATCHES = listOf(
    Swatch("Orange", Color(0xCCFF9500), Color(0x99FF3B30)),
    Swatch("Red", Color(0xCCFF3B30), Color(0x99FF3B30)),
    Swatch("Blue", Color(0xCC007AFF), Color(0x990A84FF)),
    Swatch("Cyan", Color(0xCC32ADE6), Color(0x9932ADE6)),
)
private val STRATEGY_COLOR = Color(0xCCFF3B30)

// Selectable engines. Alfa / TitanX are visual skins over the SAME Stockfish 19 NNUE
// core (branding only). Chess Queen is optional and falls back to the Stockfish core if it can't load.
private data class EngineProfile(
    val name: String, val eloMin: Int, val eloMax: Int, val maxModeElo: Int,
    val branded: Boolean = false, val optional: Boolean = false
)
private val ENGINE_PROFILES: Map<String, EngineProfile> = linkedMapOf(
    "Stockfish 19" to EngineProfile("Stockfish 19", 3200, 3600, 4000),
    "RamaChess Engine" to EngineProfile("RamaChess Engine", 3000, 3300, 3450),   // iOS port: Arasan inside
    "Alfa" to EngineProfile("Alfa", 3200, 3600, 4000, branded = true),
    "TitanX" to EngineProfile("TitanX", 3200, 3800, 4000, branded = true),
    "Stockfish 19 Lite" to EngineProfile("Stockfish 19 Lite", 2800, 3200, 3300),
    "Chess Queen" to EngineProfile("Chess Queen", 2000, 3500, 3500, optional = true),
)
private fun profileFor(name: String): EngineProfile = ENGINE_PROFILES[name] ?: ENGINE_PROFILES[com.ramachess.app.engine.EngineStore.MAIN_ENGINE_NAME]!!

private fun fenKey(fen: String): String = fen.split(" ").take(4).joinToString(" ")
private fun sqIndex(s: Square) = s.rank * 8 + s.file
private fun idxSquare(i: Int) = Square(i % 8, i / 8)
private fun swapTurnFen(fen: String): String {
    val p = fen.split(" ").toMutableList()
    if (p.size >= 4) { p[1] = if (p[1] == "w") "b" else "w"; p[3] = "-" }
    return p.joinToString(" ")
}

/**
 * The top stop of the Depth slider. Not a depth at all: it means "as deep as you can" — the engine
 * is asked for [StockfishEngine.INFINITE_DEPTH] and runs `go infinite`, so the analysis keeps
 * deepening while the position is on screen instead of stopping at a number.
 */
private const val UNLIMITED_DEPTH = 40

/**
 * Strips a node's board annotations (arrows, square fills) and its text comment. With [recurse] it
 * walks the whole subtree, so calling it on the root clears every move in the game — mainline and
 * every variation at any depth.
 */
private fun clearAnnotationsDeep(node: MoveNode, recurse: Boolean = true) {
    node.arrows.clear(); node.fills.clear(); node.comment = ""
    if (recurse) node.children.forEach { clearAnnotationsDeep(it) }
}

/**
 * Game Review that outlives the Analyser page (owner, nov03: "while reviewing I clicked Make Video"): the review
 * keeps running while the user is in the video maker, and its report (and the step it was on) is still there when
 * Back brings the user to the Analyser - the review opens again where it was. The game being reviewed is the
 * same [tree] object, so the grades it puts on the moves land in the Analyser that shows it.
 */
internal object AnalyserReview {
    // dec05: an uncaught exception ends the whole app on iOS - log it instead
    val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Main.immediate +
        kotlinx.coroutines.CoroutineExceptionHandler { _, e -> android.util.Log.e("AnalyserReview", "review job failed", e) })
    var running by mutableStateOf(false)
    var progress by mutableFloatStateOf(0f)
    var cancel by mutableStateOf(false)
    var fens by mutableStateOf<List<String>>(emptyList())
    var ucis by mutableStateOf<List<String>>(emptyList())
    var report by mutableStateOf<com.ramachess.app.engine.review.GameReport?>(null)
    /** The review's step (ply) to open on, when the user left it for Make Video; null = the summary. */
    var startAt by mutableStateOf<Int?>(null)
    var feedbackOn by mutableStateOf(false)
    /** The Analyser's game while a review runs or waits to be shown again. */
    var tree: GameTree? = null
    /** The game [report] belongs to: another game may have been loaded into [tree] meanwhile. */
    var reportRoot: MoveNode? = null
    /** "No reviews left" -> the Store: back in the Analyser the review starts by itself if one is really there now. */
    var resumeAfterStore = false
    /** When that was and for which game: later, or on another game, nothing starts by itself (it would spend a review). */
    var resumeAt = 0L
    var resumePgn = ""
    val holdsTree: Boolean get() = running || report != null
}

/** What outlives one Analyser screen: was the top engine running, and how many Analysers are on screen. */
internal object AnalyserSession {
    var analysing = false
    var open = 0
    /** Bumped when the whole app goes to the background: the Analyse button goes back to paused (owner, oct22). */
    var pauseTick by mutableStateOf(0)
    fun pauseForBackground(ctx: android.content.Context) {
        analysing = false; pauseTick++
        // Compose does not run while the app is in the background, so the screen's own effect that
        // reacts to pauseTick would only stop the engines on return: stop them here, now.
        if (open > 0) runCatching { com.ramachess.app.engine.StockfishEngine.stopAllAnalysis(ctx) }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun AnalyserScreen(navController: androidx.navigation.NavController? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val uriHandlerA = androidx.compose.ui.platform.LocalUriHandler.current
    // AnalyserPerf (nov03, "clicking Analyser takes time to load"): adb logcat -s AnalyserPerf
    remember { com.ramachess.app.data.PerfLog.analyserOpen(); 0 }
    // The engines the Analyser runs (owner, oct22: several at once, each its own panel). The first is
    // the main one: eval bar, arrows, Thinking. Stockfish 19 (or its built-in Lite) by default.
    remember { com.ramachess.app.data.PerfLog.analyserPart("AnalyseEngines.load") { AnalyseEngines.load(context) } }
    val engineChoiceId = AnalyseEngines.primary.ifEmpty { "sf19" }
    val noEngines = AnalyseEngines.ids.isEmpty()
    val engine = remember(engineChoiceId) { com.ramachess.app.data.PerfLog.analyserPart("StockfishEngine.forEngine") { StockfishEngine.forEngine(context, engineChoiceId) } }
    // Which program really runs (Stockfish 19 or its Lite) asks the disk (EngineStore.isInstalled: file
    // exists + length). It was asked in the body on EVERY recomposition - i.e. on every engine line, many
    // times a second (nov03). Now once per engine choice, and again when an engine is installed / deleted.
    val engineStoreVer by EngineStore.version.collectAsState()
    val mainRuns = remember(engineChoiceId, engineStoreVer) { AnalyseEngines.runs(context, engineChoiceId) }
    val realEngineName = remember(mainRuns, engineChoiceId) { EngineStore.spec(mainRuns)?.name ?: engineChoiceId }
    val otherEngine = mainRuns != "sf19" && mainRuns != "sf19lite"
    // The engine is a shared singleton: when the user LEAVES the analyser, the continuous deep
    // search must stop — otherwise it keeps running (at heavy user settings) and every bot move
    // elsewhere fights it for the engine, making bots slow or seemingly unresponsive.
    // "Analyser King": a minute of the Analyser on screen = a minute toward 24 hours.
    androidx.compose.runtime.LaunchedEffect(Unit) {
        Unit   // no awards in Rama Chess Analyser
    }
    // onDispose must release the engine in use NOW, not the one from the first composition.
    val currentEngine by rememberUpdatedState(engine)
    androidx.compose.runtime.DisposableEffect(Unit) {
        // The Analyser is an ad-free screen. The banner is already gated by route in the nav host;
        // this is what stops a full-screen App Open ad landing on top when the user switches back
        // into the app mid-analysis.
        com.ramachess.app.data.AdConfig.adFreeScreen = true
        AnalyserSession.open++
        onDispose {
            // A new Analyser (Study -> Analyse, back from Manage engines, a tab switch) can be composed and
            // already analysing before this old one is disposed: then leave the shared engine alone, or
            // releaseToIdle() below would silently stop the new screen's search (QA oct22).
            AnalyserSession.open--
            if (AnalyserSession.open > 0) return@onDispose
            com.ramachess.app.data.AdConfig.adFreeScreen = false
            // A running review keeps its engine as it is (it goes on during Make Video, owner nov03); it lets go when it ends.
            if (AnalyserReview.running) { currentEngine.stopAnalysis(); currentEngine.aggressiveSettings = false; return@onDispose }
            // Don't just stop the search — also free the heavy Hash/threads the user may have selected
            // (up to 6 GB on a 12 GB phone). releaseToIdle() shrinks both so nothing lingers in the
            // background; the user's settings re-apply when they come back and start analysing.
            val main = StockfishEngine.getInstance(context)
            currentEngine.releaseToIdle()
            currentEngine.aggressiveSettings = false
            if (main !== currentEngine) { main.releaseToIdle(); main.aggressiveSettings = false }
            StockfishEngine.releaseOther()      // an extra engine's process ends with the Analyser
        }
    }
    val engineStatus by engine.status.collectAsState()
    // Lines, eval, depth and the analysed position come as ONE snapshot, at most ~12 a second (nov03). Each
    // was its own collectAsState at the top of this (very large) screen, so every "info" line Stockfish
    // printed recomposed the whole Analyser body - dozens a second in the first moments of a search, just
    // when the screen opens. The newest value always arrives (at most 80 ms late), and the four values stay
    // consistent with each other (eval stored on the node only when lines and analysed FEN agree).
    // Still State delegates (read live inside coroutines such as the Think wait loop), each one only
    // invalidating the readers of its own value.
    val engineLive = remember(engine) { analyserLiveFlow(engine) }.collectAsState(initial = remember(engine) { AnalyserLive.of(engine) })
    val engineEval by remember(engineLive) { androidx.compose.runtime.derivedStateOf { engineLive.value.eval } }
    val engineDepthLive by remember(engineLive) { androidx.compose.runtime.derivedStateOf { engineLive.value.depth } }
    val engineLines by remember(engineLive) { androidx.compose.runtime.derivedStateOf { engineLive.value.lines } }
    val mainMultiPv by engine.multiPv.collectAsState()
    val analyzedFen by remember(engineLive) { androidx.compose.runtime.derivedStateOf { engineLive.value.fen } }
    // AnalyserPerf: first composition applied, first frame drawn, engine ready, first line on screen.
    val perfComposed = remember { booleanArrayOf(false) }
    androidx.compose.runtime.SideEffect { if (!perfComposed[0]) { perfComposed[0] = true; com.ramachess.app.data.PerfLog.analyser("first composition done") } }
    LaunchedEffect(Unit) {
        androidx.compose.runtime.withFrameNanos { }
        com.ramachess.app.data.PerfLog.analyser("first frame drawn")
    }
    LaunchedEffect(engine) {
        if (engine.status.value == StockfishEngine.Status.READY) { com.ramachess.app.data.PerfLog.analyser("engine was already READY"); return@LaunchedEffect }
        withTimeoutOrNull(60_000) { engine.status.first { it == StockfishEngine.Status.READY } }
        com.ramachess.app.data.PerfLog.analyser("engine READY (${engine.status.value})")
    }
    LaunchedEffect(engine) {
        withTimeoutOrNull(60_000) { engine.lines.first { it.isNotEmpty() } } ?: return@LaunchedEffect
        com.ramachess.app.data.PerfLog.analyser("first engine line (or lines already there)")
    }
    val watchdog by engine.watchdogTripped.collectAsState()
    // The count lives on the shared engine: only a stall that happens while this page is open counts here.
    val watchdogSeen = remember(engine) { engine.watchdogTripped.value }

    // While a review runs (or its report waits to be shown again) the Analyser keeps the same game object.
    val tree = remember { com.ramachess.app.data.PerfLog.analyserPart("game tree (saved analysis)") {
        AnalyserReview.tree?.takeIf { AnalyserReview.holdsTree }
            ?: (GameTree.fromJson(AppSettings.loadAnalysis() ?: "") ?: GameTree()).also { AnalyserReview.tree = it } }
    }
    var version by remember { mutableIntStateOf(0) }
    // `animTrigger` bumps once per animated step; `animMove` is the slide to play (forward = the
    // move; Back = the undone move reversed so the piece glides backward at the same speed).
    var animTrigger by remember { mutableIntStateOf(0) }
    var animMove by remember { mutableStateOf<Pair<Square, Square>?>(null) }
    var lastMoveAt by remember { mutableLongStateOf(0L) }
    fun bump() { version++ }
    fun persist() { AppSettings.saveAnalysis(tree.toJson()) }

    var flipped by remember { mutableStateOf(false) }
    // Starts the way the user left it (QA oct22: after Manage engines -> Back, a tab switch or Study -> Analyse
    // the top engine sat on "Tap Analyse to evaluate" while the extra engines, which start running, went on).
    var analysing by remember { mutableStateOf(AnalyserSession.analysing) }
    LaunchedEffect(analysing) { AnalyserSession.analysing = analysing }
    var multipv by remember { mutableIntStateOf(1) }
    // Depth / Memory / CPU cores open as the user last picked them (saved on the phone, owner nov03).
    // Clamped to what the plan and this phone allow today; the saved pick itself is never changed here.
    var depth by remember { mutableIntStateOf(com.ramachess.app.data.AnalyserPrefs.depth(20).coerceIn(8, maxOf(8, PlanCaps.engine.depth))) }
    var hashMb by remember { mutableIntStateOf(com.ramachess.app.data.AnalyserPrefs.hashMb(32).coerceIn(16, maxOf(16, minOf(PlanCaps.engine.hashMb, engine.maxHashMb())))) }
    var cpu by remember { mutableIntStateOf(com.ramachess.app.data.AnalyserPrefs.cpu(1).coerceIn(1, maxOf(1, minOf(PlanCaps.engine.threads, engine.maxThreads())))) }
    // Put the user's Memory back on the engine when the Analyser opens (leaving shrinks it to idle),
    // and again after Engine vs Engine (which restarts the engine with its own small settings).
    // Not under a running review (its own threads and table); put back when it ends.
    LaunchedEffect(engine, AnalyserReview.running) { if (!AnalyserReview.running) { engine.setHashMb(hashMb); engine.setThreads(cpu) } }
    var elo by remember { mutableStateOf<Int?>(null) }
    var maxStrength by remember { mutableStateOf(false) }
    var engineName by remember { mutableStateOf(com.ramachess.app.engine.EngineStore.MAIN_ENGINE_NAME) }
    // owner dec04: Move Feedback stays on once enabled in the settings (kept across restarts)
    var moveFeedback by remember { mutableStateOf(context.getSharedPreferences("rama_analyser_ui", android.content.Context.MODE_PRIVATE).getBoolean("moveFeedback", false)) }
    var reviewFeedbackOn by AnalyserReview::feedbackOn   // badges for the just-reviewed game only
    var upsell by remember { mutableStateOf(false) }   // premium-feature prompt (Max Mode / EvE / etc.)
    // Would RamaChess Pro open what was just tapped? (oct22) false = only Max does, so the prompt offers Max.
    var upsellPro by remember { mutableStateOf(true) }
    var suggestionArrow by remember { mutableStateOf(true) }
    var strategyMode by remember { mutableStateOf(false) }
    var strategyLines by remember { mutableIntStateOf(minOf(3, PlanCaps.engine.arrows)) }   // owner dec05: free = 2 arrow lines

    var selectedSquare by remember { mutableStateOf<Square?>(null) }
    var legalMoves by remember { mutableStateOf<List<Square>>(emptyList()) }
    var promotion by remember { mutableStateOf<Pair<Square, Square>?>(null) }
    var arrowMode by remember { mutableStateOf(false) }
    var annotIdx by remember { mutableIntStateOf(0) }
    var hintArrow by remember { mutableStateOf<Pair<String, BoardArrow>?>(null) }

    var playColor by remember { mutableStateOf<PieceColor?>(null) }
    var thinking by remember { mutableStateOf(false) }
    // "Thinking" (owner, oct22): the engine's thinking drawn on the board with words, like the bots'.
    var thinkOn by remember { mutableStateOf(false) }
    var thinkRound by remember { mutableIntStateOf(0) }
    // The best move of every extra engine (id -> position, move), drawn in the engine's colour.
    val extraBest = remember { mutableStateMapOf<String, Pair<String, String>>() }
    // owner nov06: the 2nd / 3rd engine's "+" lines get arrows too (they only had their best move)
    val extraMoves = remember { mutableStateMapOf<String, Pair<String, List<String>>>() }
    // The card being dragged (shared, so the other cards slide out of its way).
    val engineDrag = remember { EngineDrag() }
    // Running / stopped belongs to the ENGINE, not to the card's place (owner, oct22: after moving a card the
    // wrong engine kept running). Extra engines start running; the top engine follows "analysing".
    // Engines already on the list open PAUSED unless the Analyser was running in this session (owner, oct22:
    // "after the app is closed the Analyse button should be paused"). An engine added later still starts running.
    val runState = remember {
        mutableStateMapOf<String, Boolean>().apply { if (!AnalyserSession.analysing) AnalyseEngines.ids.forEach { put(it, false) } }
    }
    // App went to the background while this screen was open: come back paused.
    // Only a trip to the background WHILE this screen is open counts (a new screen must not pause
    // itself because the app was in the background at some earlier time).
    val pauseTick = AnalyserSession.pauseTick
    val pauseTickAtOpen = remember { AnalyserSession.pauseTick }
    LaunchedEffect(pauseTick) {
        if (pauseTick > pauseTickAtOpen) { analysing = false; AnalyseEngines.ids.forEach { runState[it] = false } }
    }

    var showMenu by remember { mutableStateOf(false) }
    // Engine vs Engine
    var showEve by remember { mutableStateOf(false) }
    var eveActive by remember { mutableStateOf(false) }
    var eveWhite by remember { mutableStateOf(com.ramachess.app.engine.EngineStore.MAIN_ENGINE_NAME) }
    var eveBlack by remember { mutableStateOf("Lucy") }   // free engine (cores/hash now auto-tuned per device)
    var showSettings by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }            // circular progress while scanning for engines
    var scannedEngine by remember { mutableStateOf<String?>(null) } // a loaded local/scanned engine name
    var showVs by remember { mutableStateOf(false) }
    // Play vs an engine from the card (owner, oct22): which engine, and the colour waiting for it to be on top.
    var vsEngineId by remember { mutableStateOf<String?>(null) }
    var pendingPlay by remember { mutableStateOf<PieceColor?>(null) }
    // "Play this side" (owner, oct22): an engine makes one side's moves from now on, while every engine
    // keeps analysing. White and Black can each have one - two engines then play each other.
    val sidePlayers = remember { mutableStateMapOf<PieceColor, String>() }
    var menuEngineId by remember { mutableStateOf<String?>(null) }
    var showResign by remember { mutableStateOf(false) }
    var showPaste by remember { mutableStateOf(false) }
    var showGames by remember { mutableStateOf(false) }
    var reviewSummary by remember { mutableStateOf<ReviewStats?>(null) }
    // The full Game Review (summary, step by step, retry) of the last reviewed game (owner, nov03).
    var reviewReport by AnalyserReview::report
    // Game Review v2 (owner nov03): the server hands out one review token per review (plan + coin extras);
    // "Reviews left today", the "No reviews left" sheet, and the game shown on the analysing page.
    var reviewsLeft by remember { mutableStateOf(QuotaApi.cachedReviewsLeft()?.let { (left, unlimited) -> if (unlimited) null else left }) }
    // Null above also means "unlimited", so whether the server has answered yet is kept apart (the badge shimmers until then).
    var reviewsKnown by remember { mutableStateOf(QuotaApi.cachedReviewsLeft() != null) }
    var noReviews by remember { mutableStateOf(false) }
    var buyBusy by remember { mutableStateOf(false) }
    var buyMsg by remember { mutableStateOf<String?>(null) }
    var reviewFens by AnalyserReview::fens
    var reviewUcis by AnalyserReview::ucis
    var showDetails by remember { mutableStateOf(false) }
    var moveMenuNode by remember { mutableStateOf<MoveNode?>(null) }
    var commentNode by remember { mutableStateOf<MoveNode?>(null) }
    var autoPlay by remember { mutableStateOf(false) }
    var reviewing by AnalyserReview::running
    var importingPgn by remember { mutableStateOf(false) }       // shows a loading bar in the PGN sheet
    var reviewProgress by AnalyserReview::progress   // 0..1 for the review progress bar
    var reviewCancel by AnalyserReview::cancel       // set by the Stop button
    var reviewPopupVisible by remember { mutableStateOf(false) } // centered review dialog (vs background)
    LaunchedEffect(reviewing) {
        if (!reviewing) { QuotaApi.reviewsLeft()?.let { (left, unlimited) -> reviewsLeft = if (unlimited) null else left }; reviewsKnown = true }
    }
    var showReviewHistory by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf<String?>(null) }
    fun showToast(t: String) { toast = t }
    var libVersion by remember { mutableIntStateOf(0) }
    // The library is one big JSON: read and rewritten off the main thread, one change at a time (an index
    // from the list is only right until the list changes, so a second tap waits for the new list).
    val libLock = remember { kotlinx.coroutines.sync.Mutex() }
    var libWriting by remember { mutableStateOf(false) }
    fun libWrite(work: () -> Unit) {
        if (libWriting) return
        libWriting = true
        AnalyserReview.scope.launch {
            try { withContext(Dispatchers.IO) { libLock.withLock { work() } } } finally { libWriting = false; libVersion++ }
        }
    }

    // Upload a local .pgn file (may contain many games) into the All Games PGN library.
    val pgnPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            importingPgn = true
            try {
                val n = withContext(Dispatchers.IO) { importPgnFile(context, uri) }
                libVersion++
                showToast(if (n > 0) t("Loaded {0} game(s)", n) else t("No games found in file"))
            } finally { importingPgn = false }
        }
    }

    // The current node is real Compose state so navigation always re-syncs the board / highlight /
    // eval bar / move list to the exact current ply. `version` only forces recompose for in-place
    // edits (annotations, classification) that don't change which node is current.
    var currentNode by remember { mutableStateOf(tree.current) }
    fun sync() { currentNode = tree.current }

    // Set by ▶ when the current move has more than one continuation: the chip row below the board
    // offers every alternative. It is only shown while it still matches the current node, so ANY
    // navigation (or picking a chip) dismisses it without needing to be cleared by hand.
    var branchAt by remember { mutableStateOf<MoveNode?>(null) }
    // The move whose annotations are being deleted — the dialog asks this move only vs whole game.
    var clearAnnotNode by remember { mutableStateOf<MoveNode?>(null) }
    // The move the bin is about to delete (with everything after it), waiting for the user's yes.
    var confirmDeleteMove by remember { mutableStateOf<MoveNode?>(null) }

    // What this plan allows the engine (depth / hash / cores / arrows / Max Mode). The table in
    // PlanCaps is already right; this is the server saying so, and catching a plan change.
    LaunchedEffect(SessionManager.tier, SessionManager.isSignedIn) { QuotaApi.read() }
    // Saved engines are asked again when the plan changes: a plan that ended does not keep its engines.
    LaunchedEffect(SessionManager.tier, PlanCaps.values, com.ramachess.app.data.Offers.grants, com.ramachess.app.data.Referral.unlocks) { AnalyseEngines.enforcePlan(context) }

    // "Review" from a result card / Recent games (owner nov03): start the Game Review once the game is loaded.
    var autoReview by remember { mutableStateOf(false) }
    // Consume a game/puzzle/position handed off from Play, Puzzles, or Position Setup.
    // Keyed on arrivedTick: a game from Recent games comes a moment after this page opened (owner nov06).
    // The load this page holds: an older Analyser going away while a newer one waits must not end the newer load.
    val heldTicket = remember { intArrayOf(AnalysisHandoff.ticket) }
    LaunchedEffect(AnalysisHandoff.ticket) { if (AnalysisHandoff.loadingGame && AnalyserSession.open == 1) heldTicket[0] = AnalysisHandoff.ticket }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { AnalysisHandoff.cancelLoad(heldTicket[0]) } }
    // Back while the game is on the way ends the load at once: a game arriving during the exit must not start a review.
    androidx.activity.compose.BackHandler(enabled = AnalysisHandoff.loadingGame) { AnalysisHandoff.cancelLoad(); navController?.popBackStack() }
    LaunchedEffect(AnalysisHandoff.arrivedTick) {
        if (AnalysisHandoff.loadingGame) return@LaunchedEffect
        val wantReview = AnalysisHandoff.pendingReview
        AnalysisHandoff.pendingReview = false
        if (AnalysisHandoff.hasPending()) {
            val json = AnalysisHandoff.pendingTreeJson
            val pgn = AnalysisHandoff.pendingPgn
            val fen = AnalysisHandoff.pendingFen
            val flip = AnalysisHandoff.pendingFlip
            AnalysisHandoff.pendingTreeJson = null; AnalysisHandoff.pendingPgn = null; AnalysisHandoff.pendingFen = null
            AnalysisHandoff.pendingFlip = null
            val atEnd = AnalysisHandoff.pendingAtEnd
            AnalysisHandoff.pendingAtEnd = false
            reviewFeedbackOn = false   // fresh game arriving — review badges don't carry over
            if (!reviewing) { reviewReport = null; AnalyserReview.startAt = null }   // nor does a review left open
            when {
                json != null -> GameTree.fromJson(json)?.let { copyInto(tree, it); sync(); bump(); persist() }
                fen != null -> { tree.loadFromFen(fen); sync(); bump(); persist() }
                pgn != null -> { loadPgn(tree, pgn, ::bump); sync(); persist() }
            }
            // A shared game link (owner nov06): the final position first, like a pasted PGN.
            if (atEnd && pgn != null && json == null && fen == null) {
                var end = tree.root
                while (end.children.isNotEmpty()) end = end.children.first()
                tree.current = end
                bump(); sync(); persist()
            }
            // Orient the board for the loaded game: Black wins → show from Black's side, otherwise
            // (White wins / draw / ongoing) from White's side. A later manual Flip Board stays put.
            // A puzzle says whose side it is: the solver's colour at the bottom.
            flipped = flip ?: (tree.headers["Result"] == "0-1")
            if (wantReview) autoReview = true
        }
    }

    val cur = currentNode
    val curFen = cur.fen
    val game: ChessGame = remember(cur.id, version) { ChessGame().apply { loadFen(curFen) } }
    val key = fenKey(curFen)

    // owner dec05 "my check and the opponent's check sound different - check all Rama Chess sounds": the Rama Chess order
    // (SOUND-RULES.md 2): mate > check > capture > castling > promotion > move. A move the user plays by hand = "mine"
    // (its check = mycheck); the engine's reply when it plays a side = the opponent's (check; its mate = defeat);
    // stepping / autoplay / engine-vs-engine = no side (check; mate = victory).
    fun soundForSan(san: String, mine: Boolean = false, opponent: Boolean = false) {
        if (san.isEmpty()) return
        val mate = when { '#' !in san -> 0; opponent && playColor != null -> -1; else -> 2 }
        SoundManager.forMove(mate, '+' in san, 'x' in san, san.startsWith("O-O") || san.startsWith("0-0"), '=' in san, mine)
    }

    // Single continuous analysis of the REAL position. Suggestion arrows use each line's first move
    // (side to move); Strategy arrows use the OPPONENT's moves drawn from the best line's PV (odd
    // plies). Both consume the same real analysis, so toggling never stalls on "analysing".
    LaunchedEffect(cur.id, analysing, multipv, depth, maxStrength, cpu, hashMb, suggestionArrow, strategyMode, strategyLines, engineStatus, playColor, thinkOn, engineChoiceId) {
        engine.aggressiveSettings = maxStrength || cpu > 4 || hashMb >= 1024 || depth > 30
        // No READY gate: request analysis in ANY engine state — the engine loop waits while
        // INITIALIZING and REVIVES a dead (FAILED) process. Gating on READY here meant a mid-
        // session engine death froze the analyser forever ("Engine unavailable") because nothing
        // ever asked again, so the revival path never had a reason to run.
        if (analysing && playColor == null) {
            // Top of the slider (or Max Mode) = UNLIMITED: the engine runs `go infinite` and keeps
            // deepening for as long as this position is on screen. Every other setting is a number.
            val effDepth = if (maxStrength || depth >= UNLIMITED_DEPTH) StockfishEngine.INFINITE_DEPTH else depth
            val threads = if (maxStrength) maxOf(cpu, 6) else cpu
            // Thinking needs a few lines: the best one plus the other ideas it draws faintly.
            val mpv = if (thinkOn) maxOf(multipv, 4).coerceAtMost(5) else multipv
            engine.analyze(curFen, effDepth, mpv, threads)
        } else engine.stopAnalysis()
    }

    // Store eval/best for the current node + live move-quality classification.
    LaunchedEffect(engineLines, analyzedFen, cur.id) {
        if (analysing && analyzedFen == curFen && engineLines.isNotEmpty()) {
            val line1 = engineLines.firstOrNull()
            val ev = line1?.let { it.mateWhite?.let { m -> if (m >= 0) 100.0 else -100.0 } ?: it.cpWhite?.div(100.0) }
            if (ev != null) cur.evalWhite = ev
            cur.bestUci = line1?.pvUci?.firstOrNull()
            cur.secondUci = engineLines.getOrNull(1)?.pvUci?.firstOrNull()
            // Classify the move that led here, if its parent was analysed.
            val parent = cur.parent
            if (parent?.evalWhite != null && cur.evalWhite != null && cur.color != null && cur.fromSq != null && cur.toSq != null) {
                val uci = "${cur.fromSq!!.algebraic}${cur.toSq!!.algebraic}"
                val after = ChessGame().apply { loadFen(cur.fen) }
                val sac = sacrificeApprox(after, cur.toSq!!, cur.color!!)
                val newQ = MoveClassifier.classifyNew(
                    parent.evalWhite!!, cur.evalWhite!!, cur.color == PieceColor.WHITE,
                    parent.bestUci?.startsWith(uci) == true, parent.secondUci?.startsWith(uci) == true,
                    sac, OpeningBook.isBook(cur.fen),
                    // owner dec05+dec06: a masters' move (master book / explorer list) is Book whatever the score says
                    isMasterMove = OpeningBook.isMasterBook(cur.fen) || com.ramachess.app.engine.ExplorerBook.isListed(parent.fen, cur.san),
                )
                if (cur.quality != newQ) { cur.quality = newQ; bump() }
            }
        }
    }

    LaunchedEffect(watchdog) {
        if (watchdog > watchdogSeen) {
            // Only fires on a REAL engine hang. Fall back to safe, device-appropriate settings.
            val safeCpu = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4)
            maxStrength = false; depth = 20; hashMb = 32; cpu = safeCpu; elo = null
            engine.setThreads(safeCpu); engine.setHashMb(32)
            showToast(t("Engine was stuck — restarted at safe settings"))
        }
    }

    LaunchedEffect(autoPlay) {
        while (autoPlay && isActive) {
            delay(AppSettings.autoPlayMs())   // Settings → Autoplay Speed (1–5s, default 2s)
            if (tree.current.children.isNotEmpty()) { tree.next(); val n = tree.current; if (n.fromSq != null && n.toSq != null) animMove = n.fromSq!! to n.toSq!!; sync(); animTrigger++; soundForSan(n.san); persist() } else autoPlay = false
        }
    }

    fun engineReplyIfNeeded() {
        val pc = playColor ?: return
        val g = ChessGame().apply { loadFen(tree.current.fen) }
        if (g.turn == pc || g.isGameOver()) return
        thinking = true
        val fen = tree.current.fen
        scope.launch {
            val uci = withContext(Dispatchers.Default) { engine.computeBestMove(fen, 20, 1200) }
            if (uci != null && uci.length >= 4) {
                val f = Square.fromAlgebraic(uci.substring(0, 2)); val t = Square.fromAlgebraic(uci.substring(2, 4))
                val pr = uci.getOrNull(4)
                // Only in the position it was computed for (the user may have stepped back while it thought).
                if (f != null && t != null && tree.current.fen == fen) {
                    val node = tree.play(f, t, pr)
                    if (node != null) { if (node.fromSq != null && node.toSq != null) animMove = node.fromSq!! to node.toSq!!; sync(); animTrigger++; soundForSan(node.san, opponent = true); persist() }
                }
            }
            thinking = false
        }
    }

    fun doMove(from: Square, to: Square, promo: Char?) {
        // Guard against a single gesture (tap + micro-drag) triggering the move twice.
        val now = System.currentTimeMillis()
        if (now - lastMoveAt < 250L) return
        lastMoveAt = now
        val node = tree.play(from, to, promo)
        if (node != null) {
            if (node.fromSq != null && node.toSq != null) animMove = node.fromSq!! to node.toSq!!
            sync(); animTrigger++
            selectedSquare = null; legalMoves = emptyList()
            soundForSan(node.san, mine = true); persist()
            engineReplyIfNeeded()
        }
    }

    fun tryMove(from: Square, to: Square) {
        val g = game
        if (playColor != null && g.turn != playColor) return
        val mover = g.getPiece(from) ?: return
        if (mover.color != g.turn) return
        if (to !in g.getLegalMoves(from)) { SoundManager.error(); return }
        if (mover.type == 'p' && (to.rank == 0 || to.rank == 7)) promotion = from to to else doMove(from, to, null)
    }

    fun onSquareTap(sq: Square) {
        if (thinking || arrowMode) return
        val g = game
        if (playColor != null && g.turn != playColor) return
        val piece = g.getPiece(sq)
        if (selectedSquare != null && sq in legalMoves) {
            val moving = g.getPiece(selectedSquare!!)
            if (moving?.type == 'p' && (sq.rank == 0 || sq.rank == 7)) promotion = selectedSquare!! to sq
            else doMove(selectedSquare!!, sq, null)
        } else if (piece != null && piece.color == g.turn) {
            selectedSquare = sq; legalMoves = g.getLegalMoves(sq)
        } else { selectedSquare = null; legalMoves = emptyList() }
    }

    fun newGame() {
        reviewFeedbackOn = false   // review badges belong to the reviewed game only
        tree.reset(); sync(); playColor = null; selectedSquare = null; legalMoves = emptyList()
        reviewSummary = null; hintArrow = null
        bump(); persist(); engine.newGame(); SoundManager.newGame()
    }

    // Make Video (owner, nov03): straight into the video editor with this game; Back comes here again.
    fun makeVideo() {
        if (tree.root.children.isEmpty()) { showToast(t("Play a few moves first")); return }
        showToast(t("Videos are made in the Rama Chess app."))
    }

    fun runReview() {
        // owner dec06 "opening moves in Review showing blunder": the review searched with the TOP PANEL's engine (any of 30
        // since e7dd816), but its grades / accuracy are measured for Stockfish. Game Review is Stockfish 19's, always.
        val reviewEngine = StockfishEngine.getInstance(context)
        if (reviewEngine.status.value == StockfishEngine.Status.FAILED) { showToast(t("Engine not ready")); return }   // starting = the review waits for it
        if (reviewing) { reviewPopupVisible = true; return }
        if (tree.root.children.isEmpty()) { showToast(t("No moves to review")); return }   // before the token: this must not cost a review
        reviewFeedbackOn = false
        reviewing = true; reviewCancel = false; reviewProgress = 0f; reviewPopupVisible = false
        run {
            val ln = ArrayList<MoveNode>(); var nn: MoveNode? = tree.root
            while (nn != null) { ln.add(nn); nn = nn.children.firstOrNull() }
            reviewFens = ln.map { it.fen }
            reviewUcis = ln.drop(1).map { c -> "${c.fromSq?.algebraic ?: ""}${c.toSq?.algebraic ?: ""}${c.promotion?.lowercaseChar() ?: ""}" }
        }
        // Snapshot the game being reviewed NOW, so loading another game mid-review can't make the
        // saved history entry point at the wrong game.
        val reviewedJson = tree.toJson()
        val reviewedRoot = tree.root
        val reviewedLabel = "${tree.headers["White"]?.takeIf { it.isNotBlank() } ?: "White"} vs ${tree.headers["Black"]?.takeIf { it.isNotBlank() } ?: "Black"}"
        val reviewedDate = tree.headers["Date"] ?: ""
        // Not the page's scope: the review goes on while the user makes a video meanwhile (owner, nov03).
        AnalyserReview.scope.launch {
            try {
                // One review token from the server (owner nov03): the plan's daily reviews (free / pro / max)
                // + reviews bought with coins, counted on the ACCOUNT. None left -> our own sheet (coins /
                // upgrade). Server unreachable -> the phone's own count decides (fail-open as before).
                if (Entitlements.countsReviews()) {
                    when (val tk = QuotaApi.reviewToken(jcompat.util.UUID.randomUUID().toString())) {
                        is QuotaApi.ReviewToken.NoneLeft -> { reviewsLeft = 0; QuotaApi.putReviews(0 to false); buyMsg = null; noReviews = true; return@launch }
                        is QuotaApi.ReviewToken.Granted -> { reviewsLeft = tk.left; QuotaApi.putReviews(tk.left to (tk.left == null)) }
                        QuotaApi.ReviewToken.Offline -> if (!Entitlements.canReviewToday()) { buyMsg = null; noReviews = true; return@launch }
                    }
                }
                if (tree.root !== reviewedRoot) { showToast(t("Review stopped")); return@launch }   // another game came in meanwhile
                reviewPopupVisible = true   // the analysing page
                // Every position of the main line through the app's engine (the slow part - drives the
                // progress bar), at the user's saved Analyser depth, then graded (engine/review).
                val line = ArrayList<MoveNode>()
                var n: MoveNode? = tree.root
                while (n != null) { line.add(n); n = n.children.firstOrNull() }
                if (line.size < 2) { showToast(t("No moves to review")); reviewing = false; return@launch }
                val game = com.ramachess.app.engine.review.ReviewRunner.analyse(
                    reviewEngine, tree, com.ramachess.app.engine.review.ReviewRunner.reviewDepth(depth, PlanCaps.engine.depth),
                    onProgress = { reviewProgress = it }, cancelled = { reviewCancel },
                )?.let { com.ramachess.app.ui.review.ReviewPlayers.withSource(it) }   // which side is a bot (game rating, owner nov05)
                if (game == null) { showToast(if (reviewCancel) t("Review stopped") else t("Review failed")); reviewing = false; return@launch }
                val report = withContext(Dispatchers.Default) { com.ramachess.app.engine.review.ReviewGrader.grade(game) }
                // The grades go on the reviewed game only: another game may have been loaded while this ran in the background.
                val sameGame = tree.root === reviewedRoot
                if (sameGame) com.ramachess.app.engine.review.ReviewRunner.applyToTree(tree, report)
                val stats = statsOf(report)
                AnalyserReview.reportRoot = reviewedRoot
                reviewReport = report
                // Move-feedback badges are unlocked for THIS reviewed game only (cleared when a new
                // game is started/loaded) — persistent move feedback stays premium.
                if (sameGame) reviewFeedbackOn = true
                saveReviewHistory(reviewedLabel, reviewedDate, reviewedJson, stats, line.size - 1, game.toJson())   // persist (snapshot)
                if (Entitlements.countsReviews()) AppSettings.incReviewToday()   // this phone's copy of the count
                bump(); persist(); showToast(t("Review complete"))
                // A finished review is the other good moment: the user asked for something slow
                // and got it. ReviewPrompt decides whether that is worth a prompt.
                com.ramachess.app.data.PlayReview.goodMoment(context as? android.app.Activity)
            } catch (_: Exception) { showToast(t("Review failed")) } finally {
                reviewing = false; reviewPopupVisible = false
                // The page was left while this ran: what its leaving held back (see onDispose above).
                if (AnalyserSession.open == 0) {
                    engine.releaseToIdle()
                    StockfishEngine.getInstance(context).let { main -> if (main !== engine) main.releaseToIdle() }
                    StockfishEngine.releaseOther()
                }
            }
        }
    }

    // Direct entry (owner nov03, the "Review" buttons): the review starts as soon as the engine is up.
    LaunchedEffect(autoReview) {
        if (!autoReview) return@LaunchedEffect
        withTimeoutOrNull(30_000) { engine.status.first { it == StockfishEngine.Status.READY } }
        autoReview = false
        // Back at the moment the game arrived: this page is on its way out and must not spend a review.
        if (navController != null && navController.currentDestination?.route != NavRoutes.Analyser.route) return@LaunchedEffect
        if (reviewing) { showToast(t("A review is already running")); return@LaunchedEffect }
        runReview()
    }
    // Back from the Store after "No reviews left": the review starts if one is really there now (and this is still that game).
    val cameWithGame = remember { AnalysisHandoff.hasPending() || AnalysisHandoff.loadingGame }
    LaunchedEffect(Unit) {
        if (!AnalyserReview.resumeAfterStore) return@LaunchedEffect
        AnalyserReview.resumeAfterStore = false
        if (cameWithGame || reviewing || tree.root.children.isEmpty()) return@LaunchedEffect
        // Compared by PGN, not tree.root: the tree may have been rebuilt from its saved JSON.
        if (System.currentTimeMillis() - AnalyserReview.resumeAt !in 0L..600_000L || tree.toPgn() != AnalyserReview.resumePgn) return@LaunchedEffect
        val r = QuotaApi.reviewsLeft() ?: return@LaunchedEffect
        if (r.second || (r.first ?: 0) > 0) autoReview = true
    }

    // Eval bar
    val liveMode = analysing && playColor == null && engineStatus == StockfishEngine.Status.READY &&
        analyzedFen == curFen
    val mateWhite: Int? = if (liveMode) engineLines.firstOrNull()?.mateWhite else null
    val evWhite: Double = if (liveMode) {
        engineLines.firstOrNull()?.let { it.mateWhite?.let { m -> if (m >= 0) 100.0 else -100.0 } ?: it.cpWhite?.div(100.0) } ?: (cur.evalWhite ?: 0.0)
    } else (cur.evalWhite ?: 0.0)
    val evalText = if (liveMode) engineEval else if (evWhite >= 0) "+%.1f".format(evWhite) else "%.1f".format(evWhite)
    // LINEAR −5..+5 pawn scale (see EvalScale): 0.0 => 50%, −1.8 => 32%, +5 => 100%, −5 => 0%.
    // Forced mate clamps to ±5 => fully one colour (no opposite-colour sliver). Matches the number.
    val whitePercent = EvalScale.whitePercent(evWhite)

    // Arrows: custom (persistent, this node) + live engine arrows (suggestion=green for side to
    // move / strategy=red for opponent) + hint. Engine arrows come from the single analysis, so
    // they appear/clear immediately when the modes toggle.
    val customArrows = cur.arrows.map { BoardArrow(idxSquare(it.from), idxSquare(it.to), Color(it.color.toInt())) }
    val lineOpacity = listOf(1f, 0.85f, 0.75f, 0.65f, 0.55f)
    fun lineToArrow(line: StockfishEngine.EngineLine, color: Color): BoardArrow? {
        val uci = line.pvUci.firstOrNull() ?: return null
        if (uci.length < 4) return null
        val f = Square.fromAlgebraic(uci.substring(0, 2)); val t = Square.fromAlgebraic(uci.substring(2, 4))
        return if (f != null && t != null) BoardArrow(f, t, color) else null
    }
    fun uciToArrow(uci: String, color: Color): BoardArrow? {
        if (uci.length < 4) return null
        val f = Square.fromAlgebraic(uci.substring(0, 2)); val t = Square.fromAlgebraic(uci.substring(2, 4))
        return if (f != null && t != null) BoardArrow(f, t, color) else null
    }
    val engineArrows: List<BoardArrow> = if (analysing && playColor == null && analyzedFen == curFen && engineLines.isNotEmpty()) {
        when {
            suggestionArrow ->
                engineLines.take(minOf(multipv, PlanCaps.engine.arrows))
                    .mapIndexedNotNull { i, l -> lineToArrow(l, engineColor(0).copy(alpha = lineOpacity[i.coerceIn(0, 4)])) }
            strategyMode -> {
                // Opponent's expected moves = moves at ODD plies of the best line's PV (the side NOT
                // to move). Draw up to `strategyLines` of them as red arrows (free users capped at 2).
                val pv = engineLines.first().pvUci
                val maxStrat = minOf(strategyLines, PlanCaps.engine.arrows)
                (1 until pv.size step 2).take(maxStrat).mapIndexedNotNull { i, idx ->
                    uciToArrow(pv[idx], STRATEGY_COLOR.copy(alpha = lineOpacity[i.coerceIn(0, 4)]))
                }
            }
            else -> emptyList()
        }
    } else emptyList()
    val mainExtraLines = rememberEmulatedLines(engineChoiceId, curFen, if (analysing && !mainMultiPv) multipv else 1,
        engineLines.minByOrNull { it.multipv }?.takeIf { analyzedFen == curFen })
    LaunchedEffect(cur.id) { thinkRound++ }
    // An engine that "plays this side" moves whenever it is its side's turn (and no you-vs-engine game is on).
    LaunchedEffect(cur.id, sidePlayers.toMap(), playColor) {
        if (playColor != null || sidePlayers.isEmpty()) return@LaunchedEffect
        val fen = curFen
        val g = runCatching { ChessGame().apply { loadFen(fen) } }.getOrNull() ?: return@LaunchedEffect
        // Any game end stops the engines: mate, stalemate, 50 moves, no material, or threefold over the line played.
        val lineFens = generateSequence(cur) { it.parent }.map { it.fen }.toList().reversed()
        if (g.isGameOver() || isThreefoldInFens(lineFens)) { sidePlayers.clear(); return@LaunchedEffect }
        val id = sidePlayers[g.turn] ?: return@LaunchedEffect
        delay(500)
        val eng = StockfishEngine.forEngine(context, id)
        // The whole thinking time from the settings (1-10 s), at full power: as deep and strong as it gets.
        val uci = withContext(Dispatchers.Default) { eng.computeBestMove(fen, 20, AnalyseEngines.moveSec * 1000, fullPower = true) }
        if (uci == null || uci.length < 4 || curFen != fen || sidePlayers[g.turn] != id) return@LaunchedEffect
        val f = Square.fromAlgebraic(uci.take(2)); val to = Square.fromAlgebraic(uci.drop(2).take(2))
        if (f != null && to != null) doMove(f, to, uci.getOrNull(4))
    }
    LaunchedEffect(pendingPlay, engineChoiceId) {
        val pc = pendingPlay ?: return@LaunchedEffect
        if (vsEngineId != null && AnalyseEngines.runs(context, vsEngineId!!) != AnalyseEngines.runs(context, engineChoiceId)) return@LaunchedEffect
        pendingPlay = null
        thinkOn = false; analysing = false; engine.stopAnalysis()
        playColor = pc; if (pc == PieceColor.BLACK) flipped = true
        engineReplyIfNeeded()
    }
    val thinkReady = thinkOn && analysing && playColor == null && analyzedFen == curFen && engineLines.isNotEmpty()
    // Rebuilt only when the line itself changes (not on every new depth), so the words stay put.
    val thinkKey = if (thinkReady) curFen + "|" + engineLines.sortedBy { it.multipv }.joinToString(";") { l ->
        if (l.multipv == 1) l.pvUci.take(6).joinToString(",") else l.pvUci.firstOrNull() ?: "" } else ""
    // The picture and the words come from the server (api/think-art.php); the app only draws them.
    // One look per tap, like the bots' thinking (owner, oct22): the engine thinks a moment, the server
    // draws and words it once, and it stays for this position. Any move clears it.
    var thinkArt by remember { mutableStateOf<AnalyserThink.Art?>(null) }
    var thinkFor by remember { mutableStateOf("") }      // the position the shown art belongs to
    LaunchedEffect(cur.id) { if (thinkOn && thinkFor != curFen) { thinkOn = false; thinkArt = null; thinkFor = "" } }
    LaunchedEffect(thinkOn) {
        if (!thinkOn) { thinkArt = null; thinkFor = ""; return@LaunchedEffect }
        val fen = curFen
        // Wait for a real line: depth 14, or 3 s, whichever comes first (at least one line).
        val t0 = System.currentTimeMillis()
        while (thinkOn && curFen == fen) {
            val ok = analyzedFen == fen && engineLines.isNotEmpty()
            if (ok && (engineDepthLive >= 14 || System.currentTimeMillis() - t0 > 3000)) break
            if (System.currentTimeMillis() - t0 > 12000) break
            delay(150)
        }
        if (!thinkOn || curFen != fen || engineLines.isEmpty()) return@LaunchedEffect
        val reply = AnalyserThink.fetch(fen, engineLines, thinkRound, thinkDevice(context))
        when {
            reply == null -> { showToast(t("No connection - try again")); thinkOn = false }
            reply.limited -> {
                showToast(com.ramachess.app.ui.components.BotThinkLimit.usedUpMessage(bot = false))
                thinkOn = false; upsellPro = true; upsell = true
            }
            else -> { thinkArt = reply.art; thinkFor = fen }
        }
    }
    val thinkShown = thinkArt?.takeIf { thinkFor == curFen }
    // Looks left today for a free player (the server's count); null = Premium, no badge.
    LaunchedEffect(Unit) { com.ramachess.app.ui.components.BotThinkLimit.init(context); AnalyserThink.Prefs.load(context) }
    val sharedLeft = com.ramachess.app.ui.components.BotThinkLimit.left.collectAsState().value
    val thinkLeft: Int? = if (com.ramachess.app.ui.components.BotThinkLimit.unlimited()) null else sharedLeft
    val hint = hintArrow?.takeIf { it.first == key }?.second
    val extraArrows = if (thinkOn || playColor != null) emptyList() else AnalyseEngines.ids.drop(1).mapIndexedNotNull { k, id ->
        extraBest[id]?.takeIf { it.first == curFen }?.second?.let { uciToArrow(it, engineColor(k + 1).copy(alpha = 0.85f)) }
    } + (if (thinkOn || playColor != null) emptyList() else AnalyseEngines.ids.drop(1).flatMapIndexed { k, id ->
        // the further lines of each extra engine, fading like the top engine's
        extraMoves[id]?.takeIf { it.first == curFen }?.second.orEmpty().drop(1).take(PlanCaps.engine.arrows - 1)
            .mapIndexedNotNull { i, uci -> uciToArrow(uci, engineColor(k + 1).copy(alpha = lineOpacity[(i + 1).coerceIn(0, 4)] * 0.85f)) }
    })
    val allArrows = customArrows + (if (thinkOn) thinkShown?.arrows.orEmpty() else engineArrows) + extraArrows + listOfNotNull(hint)
    val posHighlights = (if (thinkOn) thinkShown?.squares.orEmpty() else emptyMap()) +
        cur.fills.mapKeys { idxSquare(it.key) }.mapValues { Color(it.value.toInt()) }
    // Badges show when the premium Move Feedback toggle is on, OR for the game just reviewed
    // (review unlocks feedback for that one game; cleared when another game starts/loads).
    val feedbackActive = (moveFeedback && PlanCaps.engine.feedback) || reviewFeedbackOn
    val badges: Map<Square, String> = if (feedbackActive && cur.toSq != null && cur.quality != null)
        mapOf(cur.toSq!! to cur.quality!!.badgeAsset) else emptyMap()

    // Engine vs Engine: auto-play both sides from the current position until game over or Stop.
    LaunchedEffect(eveActive) {
        if (!eveActive) return@LaunchedEffect
        analysing = false; engine.stopAnalysis()
        // Device-aware tuning. Both "engines" share the one Stockfish process, so we DON'T let the
        // user dial big per-side cores/hash (that overloaded even strong phones and stalled the
        // game). Instead we read the device and pick conservative threads/hash plus a BOUNDED
        // per-move time — a fixed movetime can never hang, so EvE always plays move-by-move to the
        // real end instead of dying when one search ran long.
        val cores = engine.deviceCores(); val ramGb = engine.deviceRamGb()
        val eveThreads = (cores / 3).coerceIn(1, 2)            // ≤5 cores → 1, 6+ → 2 (leaves CPU for UI)
        val eveHash = if (ramGb >= 6.0) 128 else if (ramGb >= 3.5) 64 else 32
        val eveMoveMs = if (cores <= 4 || ramGb < 3.5) 700 else 1000
        engine.setThreads(eveThreads); engine.setHashMb(eveHash)
        val seen = HashMap<String, Int>()   // threefold-repetition guard so dead games still end
        var fails = 0
        try {
            while (eveActive && isActive) {
                val g = ChessGame().apply { loadFen(tree.current.fen) }
                if (g.isGameOver()) {
                    tree.headers["Result"] = if (g.isCheckmate()) (if (g.turn == PieceColor.WHITE) "0-1" else "1-0") else "1/2-1/2"
                    bump(); persist(); eveActive = false; break
                }
                val repKey = fenKey(tree.current.fen)
                val rep = (seen[repKey] ?: 0) + 1; seen[repKey] = rep
                if (rep >= 3) { tree.headers["Result"] = "1/2-1/2"; showToast(t("Draw by repetition")); bump(); persist(); eveActive = false; break }
                val fen = tree.current.fen
                // Bounded movetime search (never hangs). computeBestMove sets full strength MultiPV 1.
                val uci = withContext(Dispatchers.Default) { engine.computeBestMove(fen, 20, eveMoveMs) }
                if (!eveActive) break
                if (uci == null || uci.length < 4) {
                    // Engine hiccup/wedge → hard-restart (clears any stuck search), re-apply tuning, retry.
                    if (++fails >= 8) { showToast(t("Engine unavailable — EvE stopped")); eveActive = false; break }
                    engine.forceRestart(); delay(700)
                    engine.setThreads(eveThreads); engine.setHashMb(eveHash)
                    continue
                }
                fails = 0
                val f = Square.fromAlgebraic(uci.substring(0, 2)); val t = Square.fromAlgebraic(uci.substring(2, 4))
                if (f == null || t == null) { eveActive = false; break }
                val node = tree.play(f, t, uci.getOrNull(4))
                if (node == null) { eveActive = false; break }
                if (node.fromSq != null && node.toSq != null) animMove = node.fromSq!! to node.toSq!!
                sync(); animTrigger++; soundForSan(node.san); persist()
                delay(450)
            }
        } finally {
            // Whether EvE ended by checkmate/draw, Stop, or leaving — restart the engine to a clean
            // state so it's never left frozen/stuck and the heavy EvE hash/threads are released.
            engine.forceRestart()
            // Then the user's own saved Memory / cores again (owner nov03: kept until he changes them).
            engine.setHashMb(hashMb); engine.setThreads(cpu)
        }
    }

    // A phone (or a foldable) wider than it is tall. Not smallestScreenWidth: a tablet held
    // upright has plenty of width and still wants the stacked page.
    val wideAnalyser = LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }
    // Sideways with room to spare beside the board, the page is THREE panes: the board on the left,
    // the moves + engine lines in the middle, the drawing tools + opening notes on the right. A
    // narrower sideways window keeps two (board | everything else).
    val threePane = wideAnalyser && LocalConfiguration.current.let { it.screenWidthDp - it.screenHeightDp >= 420 }
    // ── Two arrangements, one set of parts ─────────────────────────────────────────────
    // The page used to be a single tall scrolling Column, which on a phone held sideways put
    // the board below the fold — you saw two and a half ranks and had to scroll to play. The
    // pieces are hoisted into slots here so both arrangements can share them: stacked and
    // scrolling in portrait, board on the LEFT and everything else down the right in
    // landscape, where the board is sized by the height it can have instead of the width.
    val analyserHeader: @Composable () -> Unit = {
            // Header (dec03: below the status bar / notch - the analyser app has no Scaffold reserving it)
            Column(Modifier.fillMaxWidth().background(IosCard).appTopBarPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, top = 2.dp, bottom = if (wideAnalyser) 4.dp else 6.dp), verticalAlignment = Alignment.CenterVertically) {
                // owner dec03: a ☰ menu icon beside the title opens the side menu (Pieces & Board, Pro, Credits, Dark/Light)
                HeaderIcon(Icons.Filled.Menu) { com.ramachess.app.ui.components.SideMenuState.isOpen = true }
                Spacer(Modifier.width(6.dp))
                // "(Pro)" here meant "professional-grade board", but it now reads as a plan badge —
                // and on a free account it read as the wrong one. The screen says what it is instead.
                Text("Rama Chess ", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = RamaDark), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Analyser", style = MaterialTheme.typography.labelLarge.copy(color = IosLabelSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                // owner nov03: Review and Make Video are icons in the title row, beside "Rama Chess Analyser";
                // "N left" (or the review's progress) is a small badge on the Review icon
                LabeledHeaderIcon(Icons.Filled.Analytics, t("Review"), active = reviewing,
                    badge = when { reviewing -> "${(reviewProgress * 100).toInt()}%"; reviewsLeft != null -> "$reviewsLeft"; else -> null },
                    badgeLoading = !reviewing && !reviewsKnown,
                ) { if (reviewing) reviewPopupVisible = true else runReview() }
                // Rama Chess Analyser: no video maker (it lives in the Rama Chess app)
                HeaderIcon(Icons.Filled.Settings) { showSettings = true }
                HeaderIcon(Icons.Filled.MoreVert) { showMenu = true }   // owner nov03: every option in this ONE corner menu
            }
            Box(Modifier.fillMaxWidth().height(0.5.dp).background(IosSeparator))
            }
    }
    val analyserMoveBar: @Composable ColumnScope.() -> Unit = {
            // 1-line move list with variations (under header, above board)
            MoveListBar(
                tree = tree, version = version, currentId = cur.id,
                onTap = { node -> autoPlay = false; tree.current = node; sync(); selectedSquare = null; legalMoves = emptyList(); persist() },
                onLong = { node -> moveMenuNode = node }
            )
            // The current move's comment. ALWAYS the same 2-line space, comment or not, so the board below
            // never moves up and down between moves (owner, oct22). A longer comment opens in full on a tap.
            run {
                var open by remember(cur.id) { mutableStateOf(false) }
                Text(cur.comment, style = MaterialTheme.typography.bodyMedium.copy(color = RamaGreenAccent, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic),
                    minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().background(IosCard)
                        .clickable(enabled = cur.comment.isNotBlank()) { open = true }.padding(horizontal = 12.dp, vertical = 4.dp))
                if (open) com.ramachess.app.ui.components.RamaDialog(title = t("Comment"), icon = Icons.Filled.ChatBubbleOutline, onDismiss = { open = false }) {
                    Text(cur.comment, style = MaterialTheme.typography.bodyLarge.copy(color = RamaDark, lineHeight = 22.sp),
                        modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()))
                }
            }

            if (eveActive) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clip(RoundedCornerShape(14.dp)).background(RamaGreenTint).padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.SmartToy, null, tint = RamaOnGreenTint, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(t("Engine vs Engine: {0} vs {1}", eveWhite, eveBlack), style = MaterialTheme.typography.labelMedium.copy(color = RamaOnGreenTint, fontWeight = FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    TextButton(onClick = { eveActive = false }) { Text(t("Stop"), color = RamaRed, fontWeight = FontWeight.SemiBold) }
                }
            }
    }
    val analyserBoard: @Composable (Modifier) -> Unit = { boardMod ->
        Box(boardMod, contentAlignment = if (wideAnalyser) Alignment.Center else Alignment.TopStart) {
            // Eval bar + board. A fixed, exactly-square board guarantees touch coords map 1:1 to the
            // drawn squares on every device (no edge bleed onto the neighbouring square).
            BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = if (wideAnalyser) 6.dp else 12.dp, vertical = if (wideAnalyser) 4.dp else 6.dp)) {
                val evalBarW = 9.dp
                val gap = 8.dp
                // Stacked, the board sits in a vertical scroll where height is unbounded, so width
                // alone would decide its size — and on a short screen that is a board taller than the
                // page. The 72%-of-display-height ceiling is the backstop for that; in portrait it is
                // never the smaller of the two, so it changes nothing there. Side by side the parent
                // already bounds the height and `maxWidth` is the square, so both terms agree.
                val screenH = LocalConfiguration.current.screenHeightDp.dp
                // Sideways the caller hands this slot a width worked out from the height it really
                // has (see the wide branch below), so the board simply takes it: the 72% backstop
                // would only shrink a board that already fits.
                // Upright, the board takes the full width (eval bar + gap + square = row width). A
                // former "leave 470dp below" height cap shrank it to ~85% of the width on phones and
                // left an empty strip beside it (owner, oct22: "Why there is much space beside the
                // chessboard?"); the 72% backstop alone still guards very short screens.
                val boardDp = if (wideAnalyser) (maxWidth - evalBarW - gap) else minOf(maxWidth - evalBarW - gap, screenH * 0.72f)
                // When the height cap wins (a short screen) the board is narrower than the row: centre it.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                EvalBar(whitePercent, evalText, flipped, mateWhite, Modifier.width(evalBarW).height(boardDp))
                Spacer(Modifier.width(gap))
                Box(Modifier.size(boardDp).pointerInput(Unit) {
                    awaitEachGesture {
                        var start: androidx.compose.ui.geometry.Offset? = null
                        var done = false
                        do {
                            val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                            val down = ev.changes.filter { it.pressed }
                            if (down.size >= 2) {
                                val c = androidx.compose.ui.geometry.Offset(down.map { it.position.x }.average().toFloat(), down.map { it.position.y }.average().toFloat())
                                if (start == null) start = c
                                else if (!done && (c - start!!).getDistance() > 70.dp.toPx()) { done = true; flipped = !flipped }
                                ev.changes.forEach { it.consume() }
                            }
                        } while (ev.changes.any { it.pressed })
                    }
                }) {
                ChessBoardAuto(
                    game = game,
                    flipped = flipped,
                    selectedSquare = selectedSquare,
                    legalMoves = legalMoves,
                    lastMove = if (cur.fromSq != null && cur.toSq != null) cur.fromSq!! to cur.toSq!! else null,
                    arrows = allArrows,
                    highlights = posHighlights,
                    badges = badges,
                    arrowMode = arrowMode,
                    animTrigger = animTrigger,
                    animMove = animMove,
                    onDrawArrow = { f, t ->
                        val sw = ANNOT_SWATCHES[annotIdx]
                        val ex = cur.arrows.indexOfFirst { it.from == sqIndex(f) && it.to == sqIndex(t) }
                        if (ex >= 0) cur.arrows.removeAt(ex) else cur.arrows.add(SerArrow(sqIndex(f), sqIndex(t), sw.arrow.toArgb().toLong()))
                        bump(); persist()
                    },
                    onToggleHighlight = { sq ->
                        val sw = ANNOT_SWATCHES[annotIdx]
                        if (cur.fills.containsKey(sqIndex(sq))) cur.fills.remove(sqIndex(sq)) else cur.fills[sqIndex(sq)] = sw.fill.toArgb().toLong()
                        bump(); persist()
                    },
                    onDragMove = { f, t -> if (!arrowMode) tryMove(f, t) },
                    onSquareClick = { onSquareTap(it) },
                    modifier = Modifier.fillMaxSize()
                )
                }
                }
            }
        }
    }
    // The bin (QA oct22: it did nothing when the move had no drawings): drawings on this move -> clear them;
    // none -> ask to delete this move and everything after it. At the start position with nothing drawn it says so.
    fun binTap() {
        when {
            cur.arrows.isNotEmpty() || cur.fills.isNotEmpty() -> { cur.arrows.clear(); cur.fills.clear(); bump(); persist() }
            !cur.isRoot -> confirmDeleteMove = cur
            else -> showToast(t("Nothing to delete"))
        }
    }
    // The drawing tools: annotation colour, draw mode, clear. Beside the Analyse button when the
    // page is stacked or two-pane; at the head of the right pane when there are three.
    val annotTools: @Composable () -> Unit = {
        IconBox(onClick = { annotIdx = (annotIdx + 1) % ANNOT_SWATCHES.size; arrowMode = true }) {
            Box(Modifier.size(18.dp).clip(CircleShape).background(ANNOT_SWATCHES[annotIdx].arrow.copy(alpha = 1f)).border(2.dp, Color.White, CircleShape))
        }
        IconBox(active = arrowMode, onClick = { arrowMode = !arrowMode }) { Icon(Icons.Filled.NorthEast, t("Draw"), tint = if (arrowMode) RamaGreenAccent else RamaDark) }
        IconBox(onClick = { binTap() }) { Icon(Icons.Filled.DeleteOutline, t("Clear"), tint = RamaDark) }
    }
    // One row (owner, oct22): the move buttons, Analyse, the arrow colour, Draw and the bin together,
    // so the page gets the space back. Slim boxes that share the width equally.
    val slimTools: @Composable RowScope.() -> Unit = {
        SlimBox(onClick = { annotIdx = (annotIdx + 1) % ANNOT_SWATCHES.size; arrowMode = true }) {
            Box(Modifier.size(18.dp).clip(CircleShape).background(ANNOT_SWATCHES[annotIdx].arrow.copy(alpha = 1f)).border(2.dp, Color.White, CircleShape))
        }
        SlimBox(active = arrowMode, onClick = { arrowMode = !arrowMode }) { Icon(Icons.Filled.NorthEast, t("Draw"), tint = if (arrowMode) RamaGreenAccent else RamaDark) }
        SlimBox(onClick = { binTap() }) { Icon(Icons.Filled.DeleteOutline, t("Clear"), tint = RamaDark) }
    }
    /** Takes an engine off the analysis (its minus, a swipe of its card, or the Engines window). */
    fun removeEngineId(id: String) {
        val wasTop = id == engineChoiceId
        if (wasTop) { engine.stopAnalysis(); thinkOn = false }
        AnalyseEngines.remove(context, id); StockfishEngine.releaseEngine(id); extraBest.remove(id); extraMoves.remove(id); runState.remove(id)
        // The next engine comes to the top with its own state (running if it was running).
        if (wasTop) analysing = AnalyseEngines.primary.takeIf { it.isNotEmpty() }?.let { runState[it] ?: true } ?: false
    }

    /** Moves a card; the engine that lands on top keeps ITS running state, the one that leaves keeps its own. */
    fun reorder(from: Int, to: Int) {
        val oldTop = engineChoiceId
        runState[oldTop] = analysing
        AnalyseEngines.move(context, from, to)
        val newTop = AnalyseEngines.primary
        if (newTop != oldTop) {
            engine.stopAnalysis(); thinkOn = false
            analysing = runState[newTop] ?: true
        }
    }
    // The other engines, each its own panel, then "Add engine" / "Manage engines". Under the top engine
    // when stacked or two-pane; at the head of the right pane when there are three.
    val analyserMoreEngines: @Composable ColumnScope.() -> Unit = {
            // The other engines, each its own panel (owner, oct22), then "Add engine".
            if (playColor == null) {
                AnalyseEngines.ids.drop(1).forEachIndexed { k, id ->
                    androidx.compose.runtime.key(id) {
                        EngineDragCard(k + 1, AnalyseEngines.ids.size, engineDrag,
                            onMove = { to -> reorder(k + 1, to) }, onRemove = { removeEngineId(id) }) {
                        ExtraEnginePanel(id, curFen, depth, PlanCaps.engine.arrows, engineColor(k + 1),
                            running = runState[id] ?: true, onRunning = { runState[id] = it },
                            onTapEngine = { menuEngineId = id }, badge = sideBadge(sidePlayers, id, context),
                            onMakeMain = { reorder(k + 1, 0) },
                            onStopPlaying = { sidePlayers.entries.removeAll { it.value == id } },
                            onBest = { uci -> if (uci == null) extraBest.remove(id) else extraBest[id] = curFen to uci },
                            onMoves = { ucis -> if (ucis.isEmpty()) extraMoves.remove(id) else extraMoves[id] = curFen to ucis },
                            onPlayLine = { uci ->
                                val f = Square.fromAlgebraic(uci.take(2)); val t = Square.fromAlgebraic(uci.drop(2).take(2))
                                if (f != null && t != null) doMove(f, t, uci.getOrNull(4))
                            },
                            onUpsell = { upsellPro = PlanCaps.proLifts(arrows = PlanCaps.engine.arrows + 1); upsell = true },
                            onRemove = { removeEngineId(id) })
                        }
                    }
                }
                AddEngineRow(
                    onRemove = { id -> removeEngineId(id) },
                    onAdd = { id ->
                        if (!AnalyseEngines.add(context, id)) {
                            val engLocked = com.ramachess.app.data.EnginePlan.engineLocked(id)
                            showToast(if (engLocked) com.ramachess.app.data.EnginePlan.lockedMessage(AnalyseEngines.name(context, id), id)
                                else com.ramachess.app.data.EnginePlan.atOnceMessage())
                            if (engLocked || !com.ramachess.app.data.Subscription.active) { upsellPro = if (engLocked) com.ramachess.app.data.EnginePlan.proOpens(id) else true; upsell = true }
                        } else if (AnalyseEngines.ids.size == 1) analysing = true
                    },
                    onOpenEngines = { navController?.navigate("engines") },
                )
            }
    }
    val analyserRest: @Composable ColumnScope.() -> Unit = {
            // Navigation (+ Analyse and the drawing tools when not playing)
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(if (playColor == null) 5.dp else 8.dp, Alignment.CenterHorizontally)) {
                // Variation-aware: inside a variation this lands on THAT variation's first move
                // (the innermost one when nested); pressing again climbs out to the enclosing
                // variation, and on the main line it goes to the game start as before.
                NavBtn(Icons.Filled.FirstPage) { autoPlay = false; tree.firstOfBranch(); sync(); SoundManager.move(); persist() }
                NavBtn(Icons.Filled.ChevronLeft) { autoPlay = false; if (tree.current.parent != null) { val undone = tree.current; tree.back(); if (undone.fromSq != null && undone.toSq != null) animMove = undone.toSq!! to undone.fromSq!!; sync(); animTrigger++; SoundManager.move(); persist() } }
                NavBtn(if (autoPlay) Icons.Filled.Pause else Icons.Filled.PlayArrow, primary = true) { autoPlay = !autoPlay }
                // At a branch point the FIRST press announces the alternatives (ding + chip row)
                // instead of silently taking the main line; the SECOND press plays the main move.
                NavBtn(Icons.Filled.ChevronRight) {
                    autoPlay = false
                    val at = tree.current
                    if (at.children.size > 1 && branchAt !== at) { branchAt = at; SoundManager.confirmation() }
                    else if (at.children.isNotEmpty()) { branchAt = null; tree.next(); val n = tree.current; if (n.fromSq != null && n.toSq != null) animMove = n.fromSq!! to n.toSq!!; sync(); animTrigger++; soundForSan(n.san); persist() }
                }
                NavBtn(Icons.Filled.LastPage) { autoPlay = false; if (tree.current.children.isNotEmpty()) { tree.lastOfLine(); sync(); soundForSan(tree.current.san); persist() } }
                if (playColor == null && !threePane) slimTools()
            }

            // Branch chooser: shown only while it still refers to the move we are standing on, so
            // picking a chip or navigating anywhere dismisses it automatically.
            branchAt?.takeIf { it === currentNode && it.children.size > 1 }?.let { at ->
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp)) {
                    Text(t("{0} continuations — pick one, or press ▶ for the main line", at.children.size),
                        style = MaterialTheme.typography.labelSmall.copy(color = IosLabelSecondary, lineHeight = 15.sp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        at.children.forEachIndexed { i, child ->
                            val num = "${child.moveNumber}${if (child.isWhiteMove) "." else "…"}"
                            ProChip(
                                if (i == 0) t("{0} (main)", num + child.san) else num + child.san,
                                selected = i == 0,
                                onClick = {
                                    branchAt = null
                                    tree.current = child
                                    if (child.fromSq != null && child.toSq != null) animMove = child.fromSq!! to child.toSq!!
                                    sync(); animTrigger++; soundForSan(child.san); persist()
                                },
                                compact = true,
                            )
                        }
                    }
                }
            }

            // Controls
            if (playColor == null) {
                // Thinking: below the one row. On = analysis runs with a few lines and the board shows
                // the engine's thinking; the words sit right under the button.
                // Thinking lives in the main engine's panel now (owner, oct22): an icon beside play/stop.

            } else {
                val playBtnPad = PaddingValues(horizontal = 6.dp)
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { if (cur.parent != null) { tree.back(); if (tree.current.parent != null && playColor != null) tree.back(); sync(); bump(); persist() } }, modifier = Modifier.weight(1f).heightIn(min = 44.dp), shape = RoundedCornerShape(12.dp), contentPadding = playBtnPad, border = androidx.compose.foundation.BorderStroke(1.dp, IosSeparator)) { Text(t("Undo"), color = RamaDark, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    OutlinedButton(onClick = { showResign = true }, modifier = Modifier.weight(1f).heightIn(min = 44.dp), shape = RoundedCornerShape(12.dp), contentPadding = playBtnPad, border = androidx.compose.foundation.BorderStroke(1.dp, RamaRed.copy(alpha = 0.35f))) { Text(t("Resign"), color = RamaRed, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    OutlinedButton(onClick = {
                        val fen = curFen; val k = key
                        scope.launch {
                            val uci = withContext(Dispatchers.Default) { engine.computeBestMove(fen, 20, 1000) }
                            if (uci != null && uci.length >= 4) {
                                val f = Square.fromAlgebraic(uci.substring(0, 2)); val t = Square.fromAlgebraic(uci.substring(2, 4))
                                if (f != null && t != null) hintArrow = k to BoardArrow(f, t, Color(0xCC34C759))
                            }
                        }
                    }, modifier = Modifier.weight(1f).heightIn(min = 44.dp), shape = RoundedCornerShape(12.dp), contentPadding = playBtnPad, border = androidx.compose.foundation.BorderStroke(1.dp, IosSeparator)) { Text(t("Hint"), color = RamaGreenAccent, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }

            // Engine panel
            val showLines = analysing && analyzedFen == curFen
            if (!noEngines) EngineDragCard(0, AnalyseEngines.ids.size, engineDrag,
                onMove = { to -> reorder(0, to) }, onRemove = { removeEngineId(engineChoiceId) }) { EnginePanel(
                // While it is searching the title shows the depth actually REACHED (which, on the
                // unlimited setting, simply keeps climbing); at rest it shows the setting, and the
                // top setting is a word, not a number.
                title = t("{0} · d{1}{2}", realEngineName,
                    if (analysing) "${engineDepthLive.coerceAtLeast(0)}"
                    else if (depth >= UNLIMITED_DEPTH || maxStrength) "∞" else "$depth",
                    if (maxStrength) " · Max" else ""),
                lines = if (showLines) (if (mainMultiPv) engineLines else engineLines.take(1) + mainExtraLines) else emptyList(),
                lineCount = multipv, baseFen = curFen,
                onChangeLines = { d ->
                    val nv = (multipv + d).coerceIn(1, 5)
                    if (nv > PlanCaps.engine.arrows) { upsellPro = PlanCaps.proLifts(arrows = nv); upsell = true } else multipv = nv
                },
                onPlayLine = { uci ->
                    val f = Square.fromAlgebraic(uci.take(2)); val t = Square.fromAlgebraic(uci.drop(2).take(2))
                    if (f != null && t != null) doMove(f, t, uci.getOrNull(4))
                },
                analysing = analysing,
                thinkOn = thinkOn, thinkLeft = thinkLeft,
                accent = engineColor(0), multiPv = true, spec = com.ramachess.app.engine.EngineStore.spec(mainRuns),
                onThink = { if (thinkOn) thinkOn = false else { thinkOn = true; if (!analysing) analysing = true } },
                onToggle = {
                    when {
                        // This engine plays a side: Stop = it stops playing (owner, oct22).
                        sidePlayers.values.contains(engineChoiceId) -> sidePlayers.entries.removeAll { it.value == engineChoiceId }
                        playColor != null -> { playColor = null; thinking = false; analysing = true }   // Pause: stop playing, analyse
                        else -> { analysing = !analysing; if (!analysing) thinkOn = false }
                    }
                },
                playing = playColor != null || sidePlayers.values.contains(engineChoiceId),
                onTapEngine = { menuEngineId = engineChoiceId },
                badge = sideBadge(sidePlayers, engineChoiceId, context),
                onRemove = { removeEngineId(engineChoiceId) },
                statusText = when (engineStatus) {
                    StockfishEngine.Status.INITIALIZING -> t("Starting engine…")
                    StockfishEngine.Status.FAILED -> t("Engine unavailable")
                    StockfishEngine.Status.READY -> if (!analysing) t("Tap Analyse to evaluate") else t("Analysing…")
                }
            ) }

            if (thinkOn && playColor == null && !noEngines)
                ThinkingWords(thinkShown?.text?.takeIf { it.isNotBlank() } ?: t("Thinking…"), copyable = thinkShown != null)
            // Sideways in three panes the other engines go to the right pane (QA oct22: it stood half empty).
            if (!threePane) analyserMoreEngines()

    }
    // The notes: the opening's name, the book continuations and the background-review strip. Under
    // the engine panel when stacked; the right pane's own column when there are three.
    val analyserNotes: @Composable ColumnScope.() -> Unit = {
            val opening = remember(cur.id, version) { OpeningBook.lookup(curFen) }
            val namedMoves = remember(cur.id, version) { OpeningBook.continuations(curFen) }
            // Opening Explorer = the master book (owner nov06: "main moves, not sidelines, the same book as the server's"):
            // the moves of api/explorer.php?db=masters, most played first. The named list only when the server has nothing
            // for this position or there is no internet.
            var masterFen by remember { mutableStateOf<String?>(null) }
            var masterMoves by remember { mutableStateOf<List<OpeningBook.Continuation>>(emptyList()) }
            val outOfBook = OpeningBook.masterLoaded && !OpeningBook.isMasterBook(curFen)
            LaunchedEffect(curFen) {
                if (!outOfBook) {
                    delay(150)   // stepping quickly through a game asks only for the position it stops on
                    val ex = try {
                        withTimeoutOrNull(6000) { com.ramachess.app.ui.screens.study.StudyApi.explorer(curFen, "masters") }
                    } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
                    masterMoves = ex?.let { mainBookMoves(it, namedMoves) } ?: emptyList()
                } else masterMoves = emptyList()
                masterFen = curFen
            }
            val bookLoading = masterFen != curFen && !outOfBook
            val continuations = if (bookLoading) emptyList() else if (masterFen == curFen && masterMoves.isNotEmpty()) masterMoves else namedMoves
            if (opening != null) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.clip(RoundedCornerShape(7.dp)).background(RamaGreenTint).padding(horizontal = 8.dp, vertical = 3.dp)) {
                        Text(opening.eco ?: "–", style = MaterialTheme.typography.labelSmall.copy(color = RamaOnGreenTint, fontWeight = FontWeight.Bold))
                    }
                    Spacer(Modifier.width(8.dp)); Text(opening.name ?: t("Unknown"), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold, color = RamaDark), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }
            }
            if (continuations.isNotEmpty() || bookLoading) ContinuationsPanel(continuations, bookLoading) { uci ->
                val f = Square.fromAlgebraic(uci.take(2)); val t = Square.fromAlgebraic(uci.drop(2).take(2))
                if (f != null && t != null) doMove(f, t, uci.getOrNull(4))
            }

            // Background indicator (shown only while the centered popup is hidden) — tap to reopen it.
            if (reviewing && !reviewPopupVisible) Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).proCard(RoundedCornerShape(14.dp), IosCard)
                    .clickable { reviewPopupVisible = true }.padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(t("Reviewing in background… {0}%", (reviewProgress * 100).toInt()), style = MaterialTheme.typography.labelMedium.copy(color = RamaDark))
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = reviewProgress.coerceIn(0f, 1f),
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                        color = RamaGreen, trackColor = RamaGrayLight
                    )
                }
                Spacer(Modifier.width(10.dp))
                Icon(Icons.Filled.OpenInFull, t("Show"), tint = RamaGreen, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.height(24.dp))
    }

    Box(Modifier.fillMaxSize().background(RamaWhite)) {
        if (wideAnalyser) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                // The board is sized by the HEIGHT of the page — all of it: the header sits over the
                // panes beside the board instead of over the board, which gives the board back the
                // 50dp a full-width header used to take from a 360dp-tall window. It is held to 55%
                // of the width so a squarer window (a tablet) still leaves the panes room.
                // 29dp = the eval bar (9) + its gap (8) + the slot's own side padding (6 + 6).
                val side = minOf(maxHeight - 8.dp, maxWidth * 0.55f - 29.dp).coerceAtLeast(120.dp)
                Row(Modifier.fillMaxSize()) {
                    analyserBoard(Modifier.width(side + 29.dp).fillMaxHeight())
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        analyserHeader()
                        if (threePane) {
                            // middle: moves + navigation + engine lines · right: tools + notes.
                            // Each pane scrolls on its own, so neither can push the other off screen.
                            Row(Modifier.fillMaxWidth().weight(1f)) {
                                Column(Modifier.weight(1.1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                                    analyserMoveBar()
                                    analyserRest()
                                    Spacer(Modifier.height(12.dp))
                                }
                                Box(Modifier.width(0.5.dp).fillMaxHeight().background(IosSeparator))
                                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                                    if (playColor == null) Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) { annotTools() }
                                    analyserMoreEngines()
                                    analyserNotes()
                                }
                            }
                        } else {
                            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
                                analyserMoveBar()
                                analyserRest()
                                analyserNotes()
                            }
                        }
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                analyserHeader()
                analyserMoveBar()
                analyserBoard(Modifier.fillMaxWidth())
                analyserRest()
                analyserNotes()
            }
        }

        // Long-press a card: a red Remove bar appears; dropping the card on it takes the engine off the
        // analysis (it stays downloaded - owner, oct22).
        if (engineDrag.idx >= 0) Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp).heightIn(min = 64.dp)
                .onGloballyPositioned { c -> val p = c.positionInRoot(); engineDrag.zoneTop = p.y; engineDrag.zoneBottom = p.y + c.size.height }
                .clip(RoundedCornerShape(16.dp)).background(if (engineDrag.over) RamaRed else RamaRed.copy(alpha = 0.75f))
                .border(2.dp, Color.White.copy(alpha = if (engineDrag.over) 0.9f else 0.4f), RoundedCornerShape(16.dp)),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Filled.RemoveCircle, null, tint = Color.White, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (engineDrag.over) t("Release to remove") else t("Drop here to remove"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        toast?.let {
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 36.dp)) {
                Surface(color = RamaInk, shape = RoundedCornerShape(20.dp), shadowElevation = 4.dp) {
                    Text(it, color = Color.White, modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp), style = MaterialTheme.typography.labelLarge)
                }
            }
            LaunchedEffect(it) { delay(1800); toast = null }
        }
    }

    // Popups
    fun moreMenuItems(): List<SheetItem> = listOf(
        SheetItem(Icons.Filled.Description, t("Game Details"), t("Players, event, date and result")) { showMenu = false; showDetails = true },
        SheetItem(Icons.Filled.Save, t("Save Game"), t("Keep this game in your library")) {
            showMenu = false
            val label = t("{0} vs {1} · {2} moves", tree.headers["White"], tree.headers["Black"], tree.tokens().count { it.node != null })
            val savedJson = tree.toJson()
            AnalyserReview.scope.launch { withContext(Dispatchers.IO) { libLock.withLock { AppSettings.saveGameFull(label, savedJson) } }; libVersion++ }
            showToast(t("Game saved"))
        },
        SheetItem(Icons.Filled.GridOn, t("Position Setup"), t("Place the pieces yourself")) { showMenu = false; PositionSetupSeed.imageUri = null; PositionSetupSeed.fen = curFen; navController?.navigate(NavRoutes.PositionSetup.route) },
        SheetItem(Icons.Filled.Image, t("Image → Position"), t("Read a board from a screenshot or photo")) { showMenu = false; navController?.navigate(NavRoutes.ScanPosition.route) },
    )
    if (showMenu) OptionsListSheet(t("Options"), { showMenu = false }, listOf(
        SheetItem(Icons.Filled.Add, t("New Game"), t("Clear the board and start over")) { showMenu = false; newGame() },
        SheetItem(Icons.Filled.SwapVert, t("Flip Board"), t("Or swipe the board with two fingers")) { showMenu = false; flipped = !flipped },
        SheetItem(Icons.Filled.ContentPaste, t("Paste PGN / FEN"), t("Load a game or a position")) { showMenu = false; showPaste = true },
        SheetItem(Icons.Filled.LibraryBooks, t("All Games PGN"), t("Your saved and imported games")) { showMenu = false; showGames = true },
        SheetItem(Icons.Filled.Memory, t("Engines"), t("Download, delete and pick engines · storage")) { showMenu = false; navController?.navigate("engines") },
        SheetItem(Icons.Filled.History, t("Review History"), t("Reviews you have run before")) { showMenu = false; showReviewHistory = true },
        SheetItem(Icons.Filled.ContentCopy, t("Copy PGN")) { showMenu = false; clipboard.setText(AnnotatedString(tree.toPgn())); if (android.os.Build.VERSION.SDK_INT < 33) showToast(t("PGN copied")) },   // 13+ shows its own "Copied" (QA oct22: two toasts)
        SheetItem(Icons.Filled.ContentCopy, t("Copy FEN"), t("This position")) { showMenu = false; clipboard.setText(AnnotatedString(curFen)); showToast(t("FEN copied")) },
        SheetItem(Icons.Filled.Gif, t("Make GIF"), t("The moves as an animation - variations first, with arrows and colours")) {
            showMenu = false
            showToast(t("Making the GIF…"))
            scope.launch {
                val uri = com.ramachess.app.ui.components.GifMaker.make(context, tree, flipped)
                if (uri == null) showToast(t("Could not make the GIF - play a few moves first"))
                else {
                    // Below Android 10 the GIF is a share-only file (no Pictures write without the storage permission).
                    if (com.ramachess.app.ui.components.GifMaker.savesToPictures) showToast(com.ramachess.app.i18n.I18n.t("GIF saved to Pictures/RamaChess"))   // the folder's real name, one word
                    runCatching {
                        context.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "image/gif"; putExtra(android.content.Intent.EXTRA_STREAM, uri)
                            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }, t("Share GIF")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            }
        },
        // owner nov03: Make Video is a button in the main bar now; the old middle "More" items follow below.
    ) + moreMenuItems(), t("Play vs {0}", realEngineName) to { showMenu = false; vsEngineId = engineChoiceId; showVs = true })


    // A Pro subscriber who meets one of these ceilings is already paying — the way on is Max.
    if (upsell) UpgradeDialog(feature = t("this analyser feature"), onDismiss = { upsell = false },
        suggest = PlanCaps.suggest(upsellPro))

    if (showEve) EngineVsEngineDialog(
        white = eveWhite, black = eveBlack,
        onWhite = { if (com.ramachess.app.data.EnginePlan.eveLocked(it)) { upsellPro = com.ramachess.app.data.EnginePlan.proOpensEve(it); upsell = true } else eveWhite = it },
        onBlack = { if (com.ramachess.app.data.EnginePlan.eveLocked(it)) { upsellPro = com.ramachess.app.data.EnginePlan.proOpensEve(it); upsell = true } else eveBlack = it },
        isLocked = { com.ramachess.app.data.EnginePlan.eveLocked(it) },
        deviceCores = engine.deviceCores(), deviceRamGb = engine.deviceRamGb(),
        scanning = false, scannedEngine = null, onScan = {},
        onStart = { showEve = false; analysing = false; eveActive = true },
        onDismiss = { showEve = false }
    )

    menuEngineId?.let { mid ->
        val sp = com.ramachess.app.engine.EngineStore.spec(AnalyseEngines.runs(context, mid))
        val turn = if (curFen.split(" ").getOrNull(1) == "b") PieceColor.BLACK else PieceColor.WHITE
        val sideName = if (turn == PieceColor.WHITE) t("White") else t("Black")
        val plays = sidePlayers.entries.firstOrNull { it.value == mid }?.key
        val place = AnalyseEngines.ids.indexOf(mid)
        RamaDialog(title = sp?.name ?: mid, subtitle = sp?.let { t("{0} Elo · engine {1}", "${it.elo}", "${place + 1}") },
            icon = Icons.Filled.Memory, onDismiss = { menuEngineId = null }, secondary = "Close" to { menuEngineId = null }) {
            sp?.let { Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.Center) { EngineAvatar(it, 64.dp) } }
            if (plays != null) {
                RamaDialogButton(t("Stop playing {0}", if (plays == PieceColor.WHITE) t("White") else t("Black")),
                    onClick = { sidePlayers.remove(plays); menuEngineId = null })
            } else {
                RamaDialogButton(t("Play this side ({0} to move)", sideName), onClick = {
                    if (playColor != null) { playColor = null }
                    sidePlayers[turn] = mid; menuEngineId = null
                    showToast(t("{0} plays {1} from now", sp?.name ?: mid, sideName))
                })
            }
            Spacer(Modifier.height(8.dp))
            sp?.profileUrl?.let { u ->
                RamaDialogButton(t("Engine profile"), onClick = { runCatching { uriHandlerA.openUri(u) } })
                Spacer(Modifier.height(8.dp))
            }
            if (place > 0) {
                RamaDialogButton(t("Move to top (main engine)"), onClick = { reorder(place, 0); menuEngineId = null })
                Spacer(Modifier.height(8.dp))
            }
            RamaDialogButton(t("Remove from analysis"), onClick = { menuEngineId = null; sidePlayers.entries.removeAll { it.value == mid }; removeEngineId(mid) })
        }
    }

    if (showVs) {
        val vsId = vsEngineId ?: engineChoiceId
        val vsName = AnalyseEngines.name(context, vsId)
        fun startAs(pc: PieceColor) {
            showVs = false
            vsEngineId = vsId
            // The engine you play is put on top (it becomes the main engine), then the game starts.
            val i = AnalyseEngines.ids.indexOfFirst { AnalyseEngines.runs(context, it) == AnalyseEngines.runs(context, vsId) }
            if (i > 0) reorder(i, 0)
            pendingPlay = pc
        }
        RamaDialog(title = t("Play vs {0}", vsName), subtitle = t("Play from this position. {0} plays the other side.", vsName),
            icon = Icons.Filled.SmartToy, onDismiss = { showVs = false }, secondary = "Cancel" to { showVs = false }) {
            com.ramachess.app.engine.EngineStore.spec(AnalyseEngines.runs(context, vsId))?.let { sp ->
                Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    EngineAvatar(sp, 64.dp)
                }
            }
            val whiteToMove = curFen.split(" ").getOrNull(1) != "b"
            RamaDialogButton(if (whiteToMove) t("Play as White (to move)") else t("Play as White"), onClick = { startAs(PieceColor.WHITE) })
            Spacer(Modifier.height(8.dp))
            RamaDialogButton(if (!whiteToMove) t("Play as Black (to move)") else t("Play as Black"), onClick = { startAs(PieceColor.BLACK) })
        }
    }

    if (showResign) RamaConfirmDialog(
        title = t("Resign this game?"), message = t("The result is recorded as a loss for you and the engine stops playing."),
        confirmLabel = t("Resign"), cancelLabel = t("Keep playing"), destructive = true, onDismiss = { showResign = false },
        onConfirm = { showResign = false; tree.headers["Result"] = if (playColor == PieceColor.WHITE) "0-1" else "1-0"; playColor = null; SoundManager.defeat(); bump(); persist() },
    )

    // Local function (compiles to a separate method — keeps the giant AnalyserScreen composable
    // method small enough to pass the ART bytecode verifier).
    fun selectEngine(name: String) {
        if (com.ramachess.app.data.EnginePlan.legacyLocked(name)) { upsellPro = PlanCaps.proOpensLegacy(name); upsell = true; return }
        engineName = name
        engine.useBundledEngine(); maxStrength = false; elo = null; engine.setElo(null)
        when (name) {
            "Stockfish 19 Lite" -> { depth = 16; cpu = 1; hashMb = 16; engine.setThreads(1); engine.setHashMb(16) }
            // Other engines keep the user's own Depth / Memory / cores (owner nov03: only he changes them).
            else -> { engine.setHashMb(hashMb) }
        }
    }
    fun onDepthChange(v: Int) { if (v > PlanCaps.engine.depth) { upsellPro = PlanCaps.proLifts(depth = v); upsell = true } else { depth = v; com.ramachess.app.data.AnalyserPrefs.saveDepth(v) } }
    // Clamp the STORED value to the device ceiling so the UI never displays a number the engine
    // silently refused (engine.setThreads/setHashMb clamp internally to the same ceilings).
    fun onHashChange(v: Int) { if (v > PlanCaps.engine.hashMb) { upsellPro = PlanCaps.proLifts(hashMb = v); upsell = true } else { hashMb = v.coerceAtMost(engine.maxHashMb()); engine.setHashMb(hashMb); com.ramachess.app.data.AnalyserPrefs.saveHashMb(hashMb) } }
    fun onCpuChange(v: Int) { if (v > PlanCaps.engine.threads) { upsellPro = PlanCaps.proLifts(threads = v); upsell = true } else { cpu = v.coerceAtMost(engine.maxThreads()); engine.setThreads(cpu); com.ramachess.app.data.AnalyserPrefs.saveCpu(cpu) } }
    fun onMaxStrengthChange(on: Boolean) {
        if (!PlanCaps.engine.maxMode) { upsellPro = false; upsell = true; return }   // Max Mode is the Max plan only
        maxStrength = on
        if (on) {
            elo = null; engine.setElo(null)
            depth = UNLIMITED_DEPTH; hashMb = 512.coerceAtMost(engine.maxHashMb()); engine.setHashMb(hashMb)
            // Leave 2 cores for the UI — engine-on-every-core froze whole phones in Max Mode.
            cpu = engine.maxThreads().coerceAtMost(PlanCaps.engine.threads); engine.setThreads(cpu)
        }
    }

    if (showSettings) SettingsDialog(
        engineName = engineName,
        onLoadLocal = { showSettings = false; navController?.navigate("engines") },
        onSelectEngine = { selectEngine(it) },
        onScanEngines = {},
        scanning = scanning,
        depth = depth, onDepth = { onDepthChange(it) },
        hashMb = hashMb, onHash = { onHashChange(it) }, hashUsedMb = engine.hashInUseMb, hashSupported = engine.supportsHash(),
        cpu = cpu, onCpu = { onCpuChange(it) },
        deviceMaxHashMb = engine.maxHashMb(), deviceMaxCores = engine.maxThreads(),
        deviceRamGb = engine.deviceRamGb(), deviceCores = engine.deviceCores(),
        elo = elo, onElo = { elo = it; engine.setElo(it) },
        maxStrength = maxStrength, onMaxStrength = { onMaxStrengthChange(it) },
        moveFeedback = moveFeedback, onMoveFeedback = { if (!PlanCaps.engine.feedback) { upsellPro = PlanCaps.PRO.feedback; upsell = true } else { moveFeedback = it; context.getSharedPreferences("rama_analyser_ui", android.content.Context.MODE_PRIVATE).edit().putBoolean("moveFeedback", it).apply() } },
        suggestionArrow = suggestionArrow, onSuggestion = { suggestionArrow = it; if (it) { strategyMode = false; analysing = true } },
        strategyMode = strategyMode, onStrategy = { strategyMode = it; if (it) { suggestionArrow = false; analysing = true } },
        strategyLines = strategyLines, onStrategyLines = { if (it > PlanCaps.engine.arrows) { upsellPro = PlanCaps.proLifts(arrows = it); upsell = true } else strategyLines = it },
        onDismiss = { showSettings = false }
    )

    if (showPaste) PasteDialog({ text ->
        showPaste = false; reviewFeedbackOn = false
        // A long pasted PGN is parsed off the main thread into a fresh tree; the screen's tree takes it over on Main.
        scope.launch {
            val loaded = GameTree()
            val ok = withContext(Dispatchers.Default) { loadPgn(loaded, text) {} }
            if (!ok) { showToast(t("Not a valid PGN/FEN")); return@launch }
            copyInto(tree, loaded)
            // owner nov06: "after I paste a PGN, show the last move" - the end of the main line, not the start
            var end = tree.root
            while (end.children.isNotEmpty()) end = end.children.first()
            tree.current = end
            bump()
            sync(); persist(); flipped = tree.headers["Result"] == "0-1"
        }
    }, { showPaste = false })

    if (showGames) GamesLibrarySheet(
        version = libVersion,
        importing = importingPgn,
        onLoad = { json -> showGames = false; reviewFeedbackOn = false; GameTree.fromJson(json)?.let { loaded -> copyInto(tree, loaded); sync(); bump(); persist(); showToast(t("Game loaded")) } },
        onUpload = { pgnPicker.launch(arrayOf("*/*")) },
        onImportUrl = { url ->
            scope.launch {
                importingPgn = true
                try {
                    val n = withContext(Dispatchers.IO) { importPgnFromUrl(url) }
                    libVersion++
                    showToast(if (n > 0) t("Imported {0} game(s)", n) else t("Couldn't import from this URL"))
                } finally { importingPgn = false }
            }
        },
        onDelete = { idx -> libWrite { AppSettings.deleteSavedGame(idx) } },
        onDeleteMany = { idxs -> libWrite { AppSettings.deleteSavedGames(idxs) } },
        onClearAll = { libWrite { AppSettings.clearSavedGames() } },
        onDismiss = { showGames = false }
    )

    if (showDetails) GameDetailsDialog(tree.headers, onSave = { bump(); persist(); showDetails = false }, onDismiss = { showDetails = false })

    moveMenuNode?.let { node ->
        OptionsListSheet(t("Move options"), { moveMenuNode = null }, listOf(
            SheetItem(Icons.Filled.ChatBubbleOutline, t("Edit Comment"), t("A note on this move")) { commentNode = node; moveMenuNode = null },
            SheetItem(Icons.Filled.Delete, t("Delete move"), t("Removes it and everything after it")) { tree.delete(node); sync(); moveMenuNode = null; bump(); persist() },
            SheetItem(Icons.Filled.CleaningServices, t("Delete annotations"), t("Clears the arrows, marks and comments")) { clearAnnotNode = node; moveMenuNode = null },
            SheetItem(Icons.Filled.Star, t("Make Main Variation")) { tree.makeMainVariation(node); moveMenuNode = null; bump(); persist() },
            SheetItem(Icons.Filled.ArrowUpward, t("Promote Variation")) { tree.promoteVariation(node); moveMenuNode = null; bump(); persist() },
        ))
    }

    confirmDeleteMove?.let { node ->
        RamaConfirmDialog(
            title = t("Delete move"), message = t("Removes it and everything after it"),
            confirmLabel = t("Delete"), destructive = true, icon = Icons.Filled.DeleteOutline,
            onConfirm = { tree.delete(node); sync(); confirmDeleteMove = null; bump(); persist() },
            onDismiss = { confirmDeleteMove = null },
        )
    }
    clearAnnotNode?.let { node ->
        // Two answers, not yes/no: this move only (the quiet one) or the whole game (the red one).
        RamaDialog(
            title = t("Delete annotations"), icon = Icons.Filled.CleaningServices, iconTint = RamaRed,
            onDismiss = { clearAnnotNode = null },
        ) {
            Text(
                t("Remove the arrows, highlights and comment from this move only, or from every move in the game?"),
                style = MaterialTheme.typography.bodyMedium.copy(color = IosLabelSecondary, fontSize = 14.5.sp, lineHeight = 21.sp),
            )
            Spacer(Modifier.height(14.dp))
            RamaDialogQuietButton(t("That move only"), onClick = {
                clearAnnotationsDeep(node, recurse = false)
                clearAnnotNode = null; bump(); persist()
            }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            RamaDialogButton(t("Whole game"), destructive = true, onClick = {
                clearAnnotationsDeep(tree.root)   // root too: it holds the start position's notes
                clearAnnotNode = null; bump(); persist()
            })
        }
    }

    commentNode?.let { node ->
        CommentDialog(node.comment, { c -> node.comment = c; commentNode = null; bump(); persist() }, { commentNode = null })
    }

    promotion?.let { (from, to) ->
        PromotionDialog(onPick = { pt -> promotion = null; doMove(from, to, pt) }, onDismiss = { promotion = null; selectedSquare = null; legalMoves = emptyList() }, white = game.turn == PieceColor.WHITE)
    }

    reviewSummary?.let { if (!reviewing) ReviewResultDialog(it) { reviewSummary = null } }
    // The full review. Closing it puts the Analyser on the move the review was showing.
    reviewReport?.let { rep ->
        if (!reviewing) com.ramachess.app.ui.review.GameReviewDialog(
            report = rep,
            startAt = AnalyserReview.startAt,
            reviewsLeft = reviewsLeft,
            // the report stays: Back from the video maker opens the review again on this move
            onMakeVideo = { ply -> AnalyserReview.startAt = ply.takeIf { it >= 0 }; makeVideo() },
            onNewGame = navController?.let { nav -> { reviewReport = null; nav.navigate(NavRoutes.GameSetup.route) } },
            tryMove = { fen -> com.ramachess.app.engine.review.ReviewRunner.evalPosition(StockfishEngine.getInstance(context), fen, maxOf(10, com.ramachess.app.engine.review.ReviewRunner.reviewDepth(depth, PlanCaps.engine.depth) - 4)) },
            // Explain = the Analyser's Thinking (owner nov05): the same lines Thinking waits for (depth 14, 4-5 lines, ~3 s)
            thinkLines = { fen -> withContext(Dispatchers.Default) { engine.thinkLinesOnce(fen, 14, maxOf(multipv, 4).coerceAtMost(5), 4_000L) } },
            onClose = { ply ->
                reviewReport = null; AnalyserReview.startAt = null
                if (ply >= 0 && AnalyserReview.reportRoot === tree.root) {
                    var node = tree.root
                    repeat(ply + 1) { node = node.children.firstOrNull() ?: node }
                    tree.current = node; sync(); bump(); persist()
                }
            },
        )
    }

    // Game Review page 1 (owner nov03): a full page - the board plays the game as each move is analysed,
    // "Analysing move 23 / 61", Run in background / Stop. When it is done the results open (GameReviewDialog).
    // While a direct "Review" waits for the engine / its token, the analysing page is already up (no flash of the Analyser).
    if (autoReview && !reviewing) com.ramachess.app.ui.review.ReviewAnalysingDialog(
        fens = listOf(tree.root.fen), ucis = emptyList(), progress = 0f, reviewsLeft = reviewsLeft,
        onBackground = { autoReview = false }, onStop = { autoReview = false },
    )
    if (reviewing && reviewPopupVisible) com.ramachess.app.ui.review.ReviewAnalysingDialog(
        fens = reviewFens, ucis = reviewUcis, progress = reviewProgress, reviewsLeft = reviewsLeft,
        onBackground = { reviewPopupVisible = false },
        onStop = { reviewCancel = true; reviewPopupVisible = false },
    )
    // Owner nov06: the page is open, the game from Recent games is on its way.
    if (AnalysisHandoff.loadingGame) androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(RamaWhite).clickable(enabled = false) { }.statusBarsPadding()) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            com.ramachess.app.ui.components.SkeletonBox(Modifier.fillMaxWidth().aspectRatio(1f))
            Spacer(Modifier.height(16.dp))
            com.ramachess.app.ui.components.SkeletonList(rows = 4)
        }
    }
    // None left today (owner nov06): the Store sells one, at the Store's own price; or upgrade.
    if (noReviews) com.ramachess.app.ui.review.NoReviewsLeftSheet(
        coins = null,
        onStore = {
            noReviews = false
            AnalyserReview.resumeAfterStore = true
            AnalyserReview.resumeAt = System.currentTimeMillis()
            AnalyserReview.resumePgn = tree.toPgn()
            com.ramachess.app.ui.screens.StoreLaunch.cat = "Extras"   // "Learn & More": where the review is sold
            Unit
        },
        onUpgrade = { noReviews = false; upsellPro = true; upsell = true },
        onDismiss = { noReviews = false },
    )

    if (showReviewHistory) ReviewHistoryDialog(
        onOpen = { treeJson, stats, entry ->
            showReviewHistory = false
            GameTree.fromJson(treeJson)?.let { loaded -> copyInto(tree, loaded); sync(); bump(); persist() }
            AnalyserReview.reportRoot = tree.root
            // A review saved since nov03 re-opens in full; an older one shows its saved counts.
            val saved = com.ramachess.app.engine.review.ReviewGame.fromJson(entry.optJSONObject("review"))
            if (saved != null) scope.launch { reviewReport = withContext(Dispatchers.Default) { com.ramachess.app.engine.review.ReviewGrader.grade(saved) } }
            else reviewSummary = stats
            reviewFeedbackOn = true // a reviewed game → its badges may show
        },
        onDismiss = { showReviewHistory = false }
    )
}

private fun copyInto(dest: GameTree, src: GameTree) {
    dest.adopt(src)
}

/** True when [fen]'s board field has 8 ranks of 8 squares and exactly one king of each colour. */
private fun isPlausibleFenBoard(fen: String): Boolean {
    val board = fen.trim().substringBefore(' ')
    val ranks = board.split('/')
    if (ranks.size != 8) return false
    for (r in ranks) {
        var n = 0
        for (c in r) {
            n += when {
                c in '1'..'8' -> c - '0'
                c in "pnbrqkPNBRQK" -> 1
                else -> return false
            }
        }
        if (n != 8) return false
    }
    return board.count { it == 'K' } == 1 && board.count { it == 'k' } == 1
}

/** Loads a pasted PGN or FEN into [tree]. Returns false (tree untouched) when the text is neither. */
private fun loadPgn(tree: GameTree, text: String, bump: () -> Unit): Boolean {
    val t = text.trim()
    if (t.isEmpty()) return false
    // Position-only FEN (a board, no moves): make it the tree's starting position.
    val fenLine = t.lines().firstOrNull { it.contains('/') && !it.trim().startsWith("[") }
    val looksFenOnly = fenLine != null && !t.contains(Regex("\\d+\\.")) && !t.contains("[FEN")
    if (looksFenOnly) {
        // Any text with a '/' used to be loaded as a FEN, giving a broken board.
        if (!isPlausibleFenBoard(fenLine!!)) return false
        tree.loadFromFen(fenLine.trim())
        applyPgnHeaders(tree, text)
        bump(); return true
    }
    // Full PGN: parse the real tree (mainline + variations + comments + annotations).
    if (tree.loadPgnTree(text)) {
        applyPgnHeaders(tree, text)   // headers run AFTER load (load reset them to defaults)
        bump(); return true
    }
    // Fallback: the old flat importer for movetext the tree parser couldn't handle.
    val g = ChessGame()
    if (g.loadPgnOrFen(text)) {
        if (g.moveHistory.isEmpty()) tree.loadFromFen(g.getFen())
        else {
            tree.reset()
            for (m in g.moveHistory) tree.play(m.from, m.to, m.promotion)
            while (tree.current.parent != null) tree.back()
        }
        applyPgnHeaders(tree, text)
        bump()
        return true
    }
    return false
}

/** Parse [White]/[Black]/[Event]/[Date]/[Result]/[ECO] from a PGN and set them on the tree,
 *  defaulting so a loaded game never shows the previous game's names: White→"White",
 *  Black→"Black", Event→"Rama Chess Game", Date→today. */
private fun applyPgnHeaders(tree: GameTree, pgn: String) {
    val today = jcompat.text.SimpleDateFormat("yyyy.MM.dd", jcompat.util.Locale.US).format(jcompat.util.Date())
    for (h in listOf("White", "Black", "Event", "Date", "Result", "ECO")) {
        val v = Regex("\\[$h\\s+\"([^\"]*)\"\\]").find(pgn)?.groupValues?.get(1)
            ?.takeIf { it.isNotBlank() && it != "?" && it != "????.??.??" }
        tree.headers[h] = v ?: when (h) {
            "White" -> t("White"); "Black" -> t("Black"); "Result" -> "*"
            "Event" -> DEFAULT_EVENT; "Date" -> today; else -> ""
        }
    }
}

internal fun sacrificeApprox(after: ChessGame, to: Square, mover: PieceColor): Boolean {
    val moved = after.getPiece(to) ?: return false
    val v = when (moved.type) { 'q' -> 9; 'r' -> 5; 'b', 'n' -> 3; else -> 0 }
    if (v < 3) return false
    val opp = if (mover == PieceColor.WHITE) PieceColor.BLACK else PieceColor.WHITE
    return after.isSquareAttacked(to, opp) && !after.isSquareAttacked(to, mover)
}

// ── Review stats ──
private data class SideStats(val accuracy: Int, val elo: Int, val counts: Map<MoveQuality, Int>)
private data class ReviewStats(val white: SideStats, val black: SideStats)

/** Accuracy points each imperfect move costs (tune freely — this is the LIVE knob). */
private object ReviewCost {
    const val INACCURACY = 4.0
    const val MISTAKE = 9.0
    const val MISSED_WIN = 10.0
    const val BLUNDER = 14.0
}

/** The history-row numbers of a full Game Review. */
private fun statsOf(r: com.ramachess.app.engine.review.GameReport): ReviewStats =
    ReviewStats(SideStats(r.white.accuracy, r.white.rating, r.white.counts), SideStats(r.black.accuracy, r.black.rating, r.black.counts))

private fun computeReviewStats(line: List<MoveNode>): ReviewStats {
    fun side(white: Boolean): SideStats {
        val moves = line.drop(1).filter { (it.color == PieceColor.WHITE) == white }
        val counts = MoveQuality.values().associateWith { q -> moves.count { it.quality == q } }
        // Accuracy from average win% loss.
        var lossSum = 0.0; var n = 0
        for (m in moves) {
            val p = m.parent ?: continue
            val pe = p.evalWhite ?: continue; val ce = m.evalWhite ?: continue
            val sign = if (white) 1.0 else -1.0
            val wpB = MoveClassifier.winPercent(pe * sign); val wpA = MoveClassifier.winPercent(ce * sign)
            lossSum += (wpB - wpA).coerceAtLeast(0.0); n++
        }
        val avgLoss = if (n > 0) lossSum / n else 0.0
        // Average loss alone DILUTES errors in short games (2 mistakes + 2 inaccuracies still
        // showed 91%). Each bad move therefore also costs a fixed accuracy amount, so the count
        // of errors matters independent of game length: inaccuracy −4, mistake −9, missed win
        // −10, blunder −14. (2 inacc + 2 mistakes ≈ 73% → ~1900 Elo, matching expectation.)
        val errorCost = (counts[MoveQuality.INACCURACY] ?: 0) * ReviewCost.INACCURACY +
                        (counts[MoveQuality.MISTAKE] ?: 0) * ReviewCost.MISTAKE +
                        (counts[MoveQuality.MISSED_WIN] ?: 0) * ReviewCost.MISSED_WIN +
                        (counts[MoveQuality.BLUNDER] ?: 0) * ReviewCost.BLUNDER
        val accuracy = (100 - avgLoss * 2.2 - errorCost).coerceIn(0.0, 100.0).roundToInt()
        // Accuracy → Elo bands:
        // 90–100% → 2600–2900 · 70–90% → 1800–2600 · 60–70% → 1400–1800 ·
        // 50–60% → 1000–1400 · 40–50% → 700–1000 · below 40% → 300–700.
        val a = accuracy.toDouble()
        fun band(x0: Double, x1: Double, y0: Double, y1: Double) =
            y0 + (y1 - y0) * ((a - x0) / (x1 - x0)).coerceIn(0.0, 1.0)
        val elo = when {
            a >= 90 -> band(90.0, 100.0, 2600.0, 2900.0)
            a >= 70 -> band(70.0, 90.0, 1800.0, 2600.0)
            a >= 60 -> band(60.0, 70.0, 1400.0, 1800.0)
            a >= 50 -> band(50.0, 60.0, 1000.0, 1400.0)
            a >= 40 -> band(40.0, 50.0, 700.0, 1000.0)
            else -> band(0.0, 40.0, 300.0, 700.0)
        }.roundToInt().coerceIn(300, 2900)
        return SideStats(accuracy, elo, counts)
    }
    return ReviewStats(side(true), side(false))
}

/** Persist a finished review (snapshot label/date/json taken at review START) so it re-opens exactly. */
private fun saveReviewHistory(label: String, date: String, treeJson: String, stats: ReviewStats, moves: Int, review: org.json.JSONObject? = null) {
    fun counts(s: SideStats): org.json.JSONObject {
        val o = org.json.JSONObject(); s.counts.forEach { (q, c) -> if (c > 0) o.put(q.id, c) }; return o
    }
    val obj = org.json.JSONObject()
        .put("label", label)
        .put("date", date)
        .put("wAcc", stats.white.accuracy).put("wElo", stats.white.elo)
        .put("bAcc", stats.black.accuracy).put("bElo", stats.black.elo)
        .put("wCounts", counts(stats.white)).put("bCounts", counts(stats.black))
        .put("moves", moves).put("tree", treeJson)
        .put("completedAt", System.currentTimeMillis())
    review?.let { obj.put("review", it) }
    AppSettings.addReviewHistory(obj)
}

/** Rebuild a ReviewStats from a stored history entry (for re-showing the popup). */
private fun reviewStatsFromJson(o: org.json.JSONObject): ReviewStats {
    fun side(accKey: String, eloKey: String, countsKey: String): SideStats {
        val c = o.optJSONObject(countsKey) ?: org.json.JSONObject()
        val counts = MoveQuality.values().associateWith { c.optInt(it.id, 0) }
        return SideStats(o.optInt(accKey), o.optInt(eloKey), counts)
    }
    return ReviewStats(side("wAcc", "wElo", "wCounts"), side("bAcc", "bElo", "bCounts"))
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun MoveListBar(tree: GameTree, version: Int, currentId: Int, onTap: (MoveNode) -> Unit, onLong: (MoveNode) -> Unit) {
    val tokens = remember(version, currentId) { tree.tokens() }
    // Exactly-three-rows tall, derived from the current font scale so three full rows always fit
    // (a fixed dp height showed only ~2 rows at larger system font sizes). Scrolls vertically for
    // more moves, and ALWAYS follows the current move: whatever ply you're on (e.g. move 17), the
    // list scrolls so that move is visible and highlighted.
    val density = LocalDensity.current
    // Each move-row is forced to EXACTLY rowDp tall, so the box (3·rowDp + padding) shows exactly 3
    // rows — no estimate, no 4th row peeking. rowDp scales with the system font size so text never
    // clips. The list scrolls vertically for more moves and always follows the current move.
    val rowDp = with(density) { 20.sp.toDp() } + 8.dp
    val barHeight = rowDp * 2 + 12.dp                     // 2 rows + padding (owner, oct22: engine card on screen)
    val rowPx = with(density) { rowDp.roundToPx() }
    val scroll = rememberScrollState()
    // Content-relative Y of the selected chip (stable under scrolling — measured against the FlowRow).
    var selectedTop by remember { mutableIntStateOf(0) }
    LaunchedEffect(currentId, selectedTop, tokens.size) {
        // Bring the current move into view, keeping one row of context above it when possible.
        scroll.animateScrollTo((selectedTop - rowPx).coerceIn(0, scroll.maxValue))
    }
    Box(Modifier.fillMaxWidth().background(IosCard).height(barHeight)
        .verticalScroll(scroll).padding(horizontal = 12.dp, vertical = 6.dp)) {
        if (tokens.isEmpty()) Text(t("No moves played yet."), style = MaterialTheme.typography.bodyMedium.copy(color = IosLabelSecondary))
        else FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            // Uniform-height cell for every token → uniform rows → exactly 3 visible. The sensor for
            // "where is the current move" lives on the CELL (its parent is the FlowRow), so its Y is
            // the row offset in the whole list — that's what the list scrolls to follow.
            tokens.forEach { tk ->
                val cellMod = Modifier.height(rowDp).then(
                    if (tk.selected) Modifier.onGloballyPositioned { selectedTop = it.positionInParent().y.roundToInt() }
                    else Modifier
                )
                Box(cellMod, contentAlignment = Alignment.CenterStart) {
                if (tk.isComment) {
                    // A long comment wrapped onto two lines in a one-line row and cut the moves (owner, oct22):
                    // in the list it is one short line now; the whole comment of the current move is under the list.
                    Text(tk.text, style = MaterialTheme.typography.bodyMedium.copy(color = RamaGreenAccent, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic),
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 150.dp).padding(horizontal = 2.dp))
                } else if (tk.node == null) {
                    Text(tk.text, style = MaterialTheme.typography.bodyMedium.copy(color = RamaGray), modifier = Modifier.padding(horizontal = 1.dp))
                } else {
                    Text(
                        tk.text,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = if (tk.selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (tk.selected) RamaOnGreenTint else if (tk.variationDepth > 0) RamaGray else RamaDark
                        ),
                        modifier = Modifier.clip(RoundedCornerShape(6.dp))
                            .background(if (tk.selected) RamaGreenTint else Color.Transparent)
                            .combinedClickable(onClick = { onTap(tk.node) }, onLongClick = { onLong(tk.node) })
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
                }
            }
        }
    }
}

/**
 * A small icon in the Analyser's title row with its word under it (owner nov03: Review, Video) and an optional
 * badge top-right ("3" reviews left, "42%" while a review runs).
 */
@Composable
private fun LabeledHeaderIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, active: Boolean = false, badge: String? = null, badgeLoading: Boolean = false, onClick: () -> Unit) {
    Box(Modifier.width(46.dp).height(48.dp).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = label, onClick = onClick), contentAlignment = Alignment.TopCenter) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 3.dp)) {
            Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(if (active) RamaGreen else RamaGreenTint), contentAlignment = Alignment.Center) {
                Icon(icon, label, tint = if (active) Color.White else RamaOnGreenTint, modifier = Modifier.size(19.dp))
            }
            Text(label, color = RamaDark, fontSize = 9.sp, lineHeight = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Clip)
        }
        // "How many reviews left" on its way (owner nov06): a shimmering badge, gone within a few seconds if no answer comes.
        val badgeShimmer = com.ramachess.app.ui.components.rememberStillLoading(badgeLoading && badge == null, 6_000L)
        if (badgeShimmer) com.ramachess.app.ui.components.SkeletonBox(Modifier.align(Alignment.TopEnd).size(15.dp), CircleShape)
        if (badge != null) Box(
            Modifier.align(Alignment.TopEnd).padding(end = 0.dp).heightIn(min = 15.dp).widthIn(min = 15.dp).clip(RoundedCornerShape(50))
                .background(RamaRed).padding(horizontal = 3.dp),
            contentAlignment = Alignment.Center,
        ) { Text(badge, color = Color.White, fontSize = 9.sp, lineHeight = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
    }
}

@Composable
private fun HeaderIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    // A 44dp touch target around a 36dp tile.
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(IosFill), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = RamaDark, modifier = Modifier.size(20.dp))
        }
    }
}

/**
 * One of the five navigation keys. They share the row's width evenly (so five of them fit a narrow
 * landscape pane as well as a phone held upright) and stop growing at 64dp, where the row centres them.
 */
@Composable
private fun RowScope.NavBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, primary: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier.weight(1f, fill = false).widthIn(max = 64.dp).fillMaxWidth().height(44.dp).clip(shape)
            .background(if (primary) RamaGreen else IosCard)
            .then(if (primary) Modifier else Modifier.border(1.dp, IosSeparator, shape))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = if (primary) Color.White else RamaDark)
    }
}

@Composable
private fun RowScope.SlimBox(active: Boolean = false, filled: Boolean = false, onClick: () -> Unit, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier.weight(1f, fill = false).widthIn(max = 64.dp).fillMaxWidth().height(44.dp).clip(shape)
            .background(when { filled -> if (active) RamaGreenDark else RamaGreen; active -> RamaGreenTint; else -> IosCard })
            .then(if (filled) Modifier else Modifier.border(1.dp, if (active) RamaGreen else IosSeparator, shape))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** The "Thinking" button of the Analyser: a full-width bar with the thinking head, cyan while on. */
@Composable
internal fun ThinkingBar(on: Boolean, onToggle: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { com.ramachess.app.ui.components.BotThinkLimit.init(context) }
    val shared = com.ramachess.app.ui.components.BotThinkLimit.left.collectAsState().value
    val free = !com.ramachess.app.ui.components.BotThinkLimit.unlimited()
    // The server decides; its last word wins over the shared count of the bots' button.
    val left = shared
    val shape = RoundedCornerShape(12.dp)
    val cyan = com.ramachess.app.ui.components.BotThink.CYAN
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).heightIn(min = 44.dp).clip(shape)
            .background(if (on) cyan.copy(alpha = 0.18f) else IosCard)
            .border(if (on) 1.5.dp else 1.dp, if (on) cyan else IosSeparator, shape)
            .clickable { onToggle() }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Filled.Psychology, null, tint = if (on) Color(0xFF0097B2) else RamaGreenAccent, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        Text(t("Thinking"), fontWeight = FontWeight.SemiBold, color = if (on) Color(0xFF0097B2) else RamaDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (free) {
            Spacer(Modifier.width(8.dp))
            Text("$left", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clip(CircleShape).background(if (left > 0) RamaGreen else RamaRed).padding(horizontal = 6.dp, vertical = 1.dp))
        }
    }
}

/** The engine's thinking in words, under the Thinking button. */
@Composable
internal fun ThinkingWords(text: String, copyable: Boolean = false) {
    val shape = RoundedCornerShape(12.dp)
    val cyan = com.ramachess.app.ui.components.BotThink.CYAN
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clip(shape)
            .background(cyan.copy(alpha = 0.08f)).border(1.dp, cyan.copy(alpha = 0.5f), shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(Icons.Filled.Psychology, null, tint = Color(0xFF0097B2), modifier = Modifier.size(18.dp).padding(top = 1.dp))
        Spacer(Modifier.width(8.dp))
        // The words can be selected, or copied whole with the button (owner, oct22).
        Box(Modifier.weight(1f)) {
            if (copyable) androidx.compose.foundation.text.selection.SelectionContainer {
                Text(text, style = MaterialTheme.typography.bodyMedium.copy(color = RamaDark, lineHeight = 20.sp))
            } else Text(text, style = MaterialTheme.typography.bodyMedium.copy(color = RamaDark, lineHeight = 20.sp))
        }
        if (copyable) {
            val clip = LocalClipboardManager.current
            val ctx = LocalContext.current
            Spacer(Modifier.width(6.dp))
            Box(Modifier.size(32.dp).clip(CircleShape).clickable {
                clip.setText(androidx.compose.ui.text.AnnotatedString(text))
                android.widget.Toast.makeText(ctx, t("Copied"), android.widget.Toast.LENGTH_SHORT).show()
            }, contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.ContentCopy, t("Copy"), tint = Color(0xFF0097B2), modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** The same salted device id the bots' thinking count uses, so one phone is one count. */
internal fun thinkDevice(context: android.content.Context): String = runCatching {
    val id = android.provider.Settings.Secure.getString(context.contentResolver, android.provider.Settings.Secure.ANDROID_ID) ?: ""
    if (id.isBlank()) "" else jcompat.security.MessageDigest.getInstance("SHA-256").digest(("rc-think:$id").toByteArray())
        .joinToString("") { "%02x".format(it) }
}.getOrDefault("")

@Composable
private fun IconBox(active: Boolean = false, onClick: () -> Unit, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(Modifier.height(44.dp).widthIn(min = 44.dp).clip(shape).background(if (active) RamaGreenTint else IosCard).border(1.dp, if (active) RamaGreen else IosSeparator, shape).clickable(onClick = onClick).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) { content() }
}

@Composable
internal fun EvalBar(whitePercent: Float, label: String, flipped: Boolean, mateWhite: Int?, modifier: Modifier = Modifier) {
    // Forced mate => fully one colour (no opposite sliver). Otherwise the linear −5..+5 split.
    val target = when {
        mateWhite != null && mateWhite >= 0 -> 1f
        mateWhite != null && mateWhite < 0 -> 0f
        else -> (whitePercent / 100f).coerceIn(0f, 1f)
    }
    // Smooth: the boundary glides only when the real eval changes (kills the "dancing" flicker).
    val frac by animateFloatAsState(targetValue = target, animationSpec = tween(durationMillis = 280), label = "evalFrac")
    // Chess-natural colours that DON'T flip with the theme — the white pieces' share must stay light
    // and the black pieces' share dark in BOTH modes. (The old code used IosGroupedBg, which is
    // near-black in dark mode, so the whole bar went black.)
    val dark = LocalDarkTheme.current
    val whiteShare = Color(0xFFF1F1F3)   // white pieces
    val blackShare = Color(0xFF2B2B2F)   // black pieces
    val borderCol = if (dark) IosLabelSecondary else IosLabelTertiary
    // White fills from the side the white pieces are on (bottom normally, top when flipped).
    val whiteAlign = if (flipped) Alignment.TopCenter else Alignment.BottomCenter
    Box(modifier.fillMaxHeight().clip(RoundedCornerShape(7.dp)).background(blackShare)
        .border(1.dp, borderCol, RoundedCornerShape(7.dp))) {
        Box(Modifier.fillMaxWidth().fillMaxHeight(frac).background(whiteShare).align(whiteAlign))
        // (eval number label removed — the bar alone shows the advantage)
    }
}

/** Each engine's own colour, in the order they sit (owner, oct22): the first green, then blue, orange... */
internal val ENGINE_COLORS = listOf(
    Color(0xFF34C759), Color(0xFF2F7BFF), Color(0xFFFF9500), Color(0xFFAF52DE),
    Color(0xFFE0479E), Color(0xFF00B8D9), Color(0xFFFF3B30), Color(0xFFFFCC00),
)
internal fun engineColor(i: Int) = ENGINE_COLORS[i % ENGINE_COLORS.size]

/**
 * One engine (owner, oct22): name, depth and every button on ONE small row - lines -/+, Thinking (the
 * top engine only), play/stop, minus - then its lines. [accent] = the engine's own colour.
 */
@Composable
private fun EnginePanel(title: String, lines: List<StockfishEngine.EngineLine>, lineCount: Int, baseFen: String, onChangeLines: (Int) -> Unit, onPlayLine: (String) -> Unit, analysing: Boolean, statusText: String,
                        onToggle: (() -> Unit)? = null, onRemove: (() -> Unit)? = null,
                        thinkOn: Boolean = false, thinkLeft: Int? = null, onThink: (() -> Unit)? = null,
                        accent: Color = Color(0xFF34C759), multiPv: Boolean = true, spec: com.ramachess.app.engine.EngineSpec? = null,
                        playing: Boolean = false, onTapEngine: (() -> Unit)? = null, badge: String? = null) {
    val cardShape = RoundedCornerShape(14.dp)
    val shown = if (multiPv) lineCount else 1
    Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 3.dp)) {
        Column(Modifier.fillMaxWidth().clip(cardShape).background(IosCard).border(1.dp, accent.copy(alpha = 0.55f), cardShape)
            .padding(start = 8.dp, end = 6.dp, top = 5.dp, bottom = 6.dp)) {
            Row(Modifier.fillMaxWidth().height(32.dp), verticalAlignment = Alignment.CenterVertically) {
                // Tap the picture or the name: play this engine from the position (owner, oct22).
                Row(Modifier.clip(RoundedCornerShape(8.dp)).then(if (onTapEngine != null) Modifier.clickable(onClick = onTapEngine) else Modifier),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (spec != null) EngineAvatar(spec, 26.dp, accent) else Box(Modifier.size(10.dp).clip(CircleShape).background(accent))
                }
                Spacer(Modifier.width(6.dp))
                // Name, then Thinking right beside it (owner, oct22); the buttons sit at the end.
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, modifier = Modifier.weight(1f, fill = false).then(if (onTapEngine != null) Modifier.clickable(onClick = onTapEngine) else Modifier), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold, color = RamaDark),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    // ▾ tells the card is tappable: it opens the engine's options (owner, oct22).
                    if (onTapEngine != null) Icon(Icons.Filled.ArrowDropDown, t("Engine options"), tint = IosLabelSecondary,
                        modifier = Modifier.size(20.dp).clip(CircleShape).clickable(onClick = onTapEngine))
                    if (badge != null) Text(badge, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 2.dp).clip(RoundedCornerShape(6.dp)).background(accent).padding(horizontal = 5.dp, vertical = 1.dp))
                    if (onThink != null) {
                        Spacer(Modifier.width(6.dp))
                    Box {
                        val cyan = com.ramachess.app.ui.components.BotThink.CYAN
                        Box(Modifier.size(30.dp).clip(CircleShape).background(if (thinkOn) cyan.copy(alpha = 0.22f) else IosFill)
                            .border(if (thinkOn) 1.5.dp else 1.dp, if (thinkOn) cyan else IosSeparator, CircleShape).clickable(onClick = onThink),
                            contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Psychology, t("Thinking"), tint = if (thinkOn) Color(0xFF0097B2) else RamaGreenAccent, modifier = Modifier.size(19.dp))
                        }
                        if (thinkLeft != null) Text("$thinkLeft", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, lineHeight = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp).clip(CircleShape)
                                .background(if (thinkLeft > 0) RamaGreen else RamaRed).padding(horizontal = 3.dp))
                    }
                }
                }
                Spacer(Modifier.width(4.dp))
                // lines - n +  (an engine that can show only one line keeps 1)
                MiniBtn(Icons.Filled.Remove, enabled = multiPv && lineCount > 1, tint = RamaDark) { onChangeLines(-1) }
                Text("$shown", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = RamaDark, modifier = Modifier.padding(horizontal = 3.dp))
                MiniBtn(Icons.Filled.Add, enabled = multiPv && lineCount < 5, tint = RamaDark) { onChangeLines(1) }
                if (onToggle != null) {
                    Spacer(Modifier.width(4.dp))
                    Box(Modifier.size(30.dp).clip(CircleShape).background(accent).clickable(onClick = onToggle), contentAlignment = Alignment.Center) {
                        Icon(when { playing -> Icons.Filled.Pause; analysing -> Icons.Filled.Stop; else -> Icons.Filled.PlayArrow },
                            when { playing -> t("Pause"); analysing -> t("Stop"); else -> t("Analyse") }, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
                if (onRemove != null) {
                    Spacer(Modifier.width(4.dp))
                    Box(Modifier.size(30.dp).clip(CircleShape).background(IosFill).clickable(onClick = onRemove), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Remove, t("Remove engine"), tint = RamaRed, modifier = Modifier.size(18.dp))
                    }
                }
            }
            if (badge != null) {
                // This engine is PLAYING a side (owner, oct22): say it plainly, no lines meanwhile.
                Row(Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(8.dp)).background(accent.copy(alpha = 0.18f))
                    .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    val pulse by androidx.compose.animation.core.rememberInfiniteTransition(label = "playPulse")
                        .animateFloat(0.35f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(700),
                            androidx.compose.animation.core.RepeatMode.Reverse), label = "playDot")
                    Box(Modifier.size(9.dp).clip(CircleShape).background(accent.copy(alpha = pulse)))
                    Spacer(Modifier.width(8.dp))
                    Text(t("Playing {0} - makes its moves itself", badge), color = RamaDark, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(t("■ Stop"), color = RamaRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            } else if (!analysing || lines.isEmpty()) Text(statusText.ifEmpty { "…" }, style = MaterialTheme.typography.bodySmall.copy(color = IosLabelSecondary),
                modifier = Modifier.padding(start = 2.dp, top = 2.dp))
            else lines.sortedBy { it.multipv }.take(shown).forEach { line ->
                val sans = line.pvSan.ifEmpty { pvToSan(baseFen, line.pvUci, line.pvUci.size) }
                val pvScroll = rememberScrollState()
                Row(Modifier.fillMaxWidth().padding(top = 3.dp).clip(RoundedCornerShape(8.dp)).background(IosFill)
                    .clickable { line.pvUci.firstOrNull()?.let(onPlayLine) }.height(28.dp).padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    val neg = (line.cpWhite ?: 0) < 0 || (line.mateWhite ?: 0) < 0
                    Box(Modifier.widthIn(min = 42.dp).clip(RoundedCornerShape(5.dp)).background(if (neg) Color(0xFF2C2C2E) else accent)
                        .padding(horizontal = 5.dp, vertical = 1.dp), contentAlignment = Alignment.Center) {
                        Text(line.scoreText, color = Color.White, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.width(6.dp)); Text(sans, style = MaterialTheme.typography.bodySmall.copy(color = RamaDark), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).horizontalScroll(pvScroll))
                }
            }
        }
    }
}

@Composable
private fun MiniBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, enabled: Boolean, tint: Color, onClick: () -> Unit) {
    Box(Modifier.size(26.dp).clip(CircleShape).background(IosFill).clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = if (enabled) tint else IosLabelTertiary, modifier = Modifier.size(15.dp))
    }
}

private fun pvToSan(fen: String, uci: List<String>, max: Int): String {
    return try {
        val g = ChessGame().apply { loadFen(fen) }
        val out = StringBuilder(); var moveNo = fen.split(" ").getOrNull(5)?.toIntOrNull() ?: 1; var first = true
        for ((i, u) in uci.withIndex()) {
            if (i >= max || u.length < 4) break
            val f = Square.fromAlgebraic(u.substring(0, 2)) ?: break; val t = Square.fromAlgebraic(u.substring(2, 4)) ?: break
            val white = g.turn == PieceColor.WHITE
            if (!g.makeMove(f, t, u.getOrNull(4))) break
            val san = g.moveHistory.last().san
            if (white) out.append("$moveNo. ") else if (first) out.append("$moveNo... ")
            out.append(san).append(' '); if (!white) moveNo++; first = false
        }
        out.toString().trim().ifEmpty { uci.joinToString(" ") }
    } catch (_: Exception) { uci.joinToString(" ") }
}

/**
 * The main moves of a position: same rule as the master book (at least 5 games), and at least 2% of the games played
 * from here so one-off sidelines stay out. The server sends them most played first; the top move always stays.
 */
private fun mainBookMoves(ex: com.ramachess.app.ui.screens.study.StudyApi.Explorer, named: List<OpeningBook.Continuation>): List<OpeningBook.Continuation> {
    val total = ex.total.coerceAtLeast(1L)
    fun plain(s: String) = s.trimEnd('+', '#', '!', '?')
    return com.ramachess.app.engine.ExplorerBook.mainMoves(ex).map { m ->
        OpeningBook.Continuation(m.uci, m.san, named.firstOrNull { plain(it.san) == plain(m.san) }?.leadsTo, m.total, ((m.total * 100 + total / 2) / total).toInt())
    }
}

private fun shortCount(n: Long): String = when {
    n >= 1_000_000 -> "%.1fM".format(jcompat.util.Locale.US, n / 1_000_000.0)
    n >= 10_000 -> "${n / 1000}k"
    n >= 1_000 -> "%.1fk".format(jcompat.util.Locale.US, n / 1000.0)
    else -> n.toString()
}

@Composable
private fun ContinuationsPanel(items: List<OpeningBook.Continuation>, loading: Boolean, onPlay: (String) -> Unit) {
    var expanded by remember { mutableStateOf(true) }
    val cardShape = RoundedCornerShape(16.dp)
    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        Column(Modifier.fillMaxWidth().proCard(cardShape, IosCard)) {
            Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }.heightIn(min = 44.dp).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.MenuBook, null, tint = RamaGreenAccent, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                Text(t("Opening Explorer"), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, color = RamaDark), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Box(Modifier.clip(CircleShape).background(RamaGreenTint).padding(horizontal = 8.dp, vertical = 2.dp)) { Text(if (loading) "…" else "${items.size}", color = RamaOnGreenTint, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)) }
                Spacer(Modifier.width(4.dp)); ExpandArrow(expanded)
            }
            // The moves on their way: three rows of their shape, so the panel does not jump when they arrive.
            if (expanded && loading && items.isEmpty()) {
                val shimmer = com.ramachess.app.ui.components.rememberShimmer()
                repeat(3) { i ->
                    Box(Modifier.fillMaxWidth().height(0.5.dp).padding(start = 12.dp).background(IosSeparator))
                    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        com.ramachess.app.ui.components.SkeletonBox(Modifier.width(48.dp).height(24.dp), RoundedCornerShape(20.dp), shimmer)
                        Spacer(Modifier.width(10.dp))
                        com.ramachess.app.ui.components.SkeletonBox(Modifier.fillMaxWidth(floatArrayOf(0.55f, 0.42f, 0.5f)[i]).height(12.dp), shimmer = shimmer)
                    }
                }
            }
            if (expanded) items.take(20).forEach { c ->
                Box(Modifier.fillMaxWidth().height(0.5.dp).padding(start = 12.dp).background(IosSeparator))
                Row(Modifier.fillMaxWidth().clickable { onPlay(c.uci) }.heightIn(min = 44.dp).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.widthIn(min = 48.dp).clip(RoundedCornerShape(20.dp)).background(RamaGreenTint).padding(horizontal = 10.dp, vertical = 4.dp), contentAlignment = Alignment.Center) { Text(c.san, style = MaterialTheme.typography.labelMedium.copy(color = RamaOnGreenTint, fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    Spacer(Modifier.width(10.dp)); Text(c.leadsTo ?: "", style = MaterialTheme.typography.bodyMedium.copy(color = RamaDark), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (c.games > 0) { Spacer(Modifier.width(6.dp)); Text("${c.sharePct}% · ${shortCount(c.games)}", style = MaterialTheme.typography.labelSmall.copy(color = IosLabelSecondary), maxLines = 1) }
                    Icon(Icons.Filled.ChevronRight, null, tint = IosLabelTertiary, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsDialog(
    engineName: String, onLoadLocal: () -> Unit, onSelectEngine: (String) -> Unit, onScanEngines: () -> Unit, scanning: Boolean,
    depth: Int, onDepth: (Int) -> Unit, hashMb: Int, onHash: (Int) -> Unit, hashUsedMb: Int = 0, hashSupported: Boolean = true, cpu: Int, onCpu: (Int) -> Unit,
    deviceMaxHashMb: Int, deviceMaxCores: Int, deviceRamGb: Double, deviceCores: Int,
    elo: Int?, onElo: (Int?) -> Unit, maxStrength: Boolean, onMaxStrength: (Boolean) -> Unit,
    moveFeedback: Boolean, onMoveFeedback: (Boolean) -> Unit, suggestionArrow: Boolean, onSuggestion: (Boolean) -> Unit,
    strategyMode: Boolean, onStrategy: (Boolean) -> Unit, strategyLines: Int, onStrategyLines: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val sl = SliderDefaults.colors(thumbColor = RamaGreen, activeTrackColor = RamaGreen, inactiveTrackColor = IosSeparator)
    val note = MaterialTheme.typography.labelSmall.copy(color = IosLabelSecondary, fontSize = 12.sp, lineHeight = 16.sp)
    val valueStyle = MaterialTheme.typography.bodyMedium.copy(color = RamaGreenAccent, fontWeight = FontWeight.SemiBold)
    val prof = profileFor(engineName)
    // This plan's ceilings, so every lock tag names the number THIS user may reach rather than
    // a single "Premium" yes/no (Pro pays and is still capped).
    val caps = PlanCaps.engine
    var memExpanded by remember { mutableStateOf(false) }
    var engineExpanded by remember { mutableStateOf(false) }
    val hashLabel = if (hashMb >= 1024) "${hashMb / 1024} GB" else "$hashMb MB"
    // The house pop-up: a card with a header and a scrolling body, the green "Done" always in reach
    // (it fits a 360dp-tall sideways window). Every control keeps its callback; only the look moved
    // from a full-screen page to the kit's sections, grouped rows and steppers.
    RamaDialog(
        title = t("Engine settings"), subtitle = t("Adjust the engine parameters."),
        icon = Icons.Filled.Settings, onDismiss = onDismiss, primary = "Done" to onDismiss, maxWidth = 520.dp, fullScreen = true,
    ) {
                // ── Playback: the ▶ button's delay between moves (1–5s, default 2s) ──
                RamaDialogSection(t("Playback"))
                RamaDialogGroup {
                    RamaDialogRow(Icons.Filled.PlayArrow, t("Autoplay speed")) {
                        RamaStepper(AppSettings.autoPlaySec.coerceIn(1, 5), 1, 5, onChange = { AppSettings.updateAutoPlaySec(it) }) { "${it}s" }
                    }
                    RamaDialogNote(t("Delay between moves when ▶ plays through a game."))
                }

                // ── Thinking: arrows 3-5 (default 3) and the commentary style (owner, oct22) ──
                RamaDialogSection(t("Thinking"))
                RamaDialogGroup {
                    val tctx = LocalContext.current
                    LaunchedEffect(Unit) { AnalyserThink.Prefs.load(tctx) }
                    RamaDialogRow(Icons.Filled.NorthEast, t("Thinking arrows")) {
                        RamaStepper(AnalyserThink.Prefs.arrows, 3, 5, onChange = { AnalyserThink.Prefs.setArrows(tctx, it) })
                    }
                    RamaDialogDivider()
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text(t("Commentary length"), style = MaterialTheme.typography.bodyMedium.copy(color = RamaDark, fontWeight = FontWeight.SemiBold))
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("short" to "Short", "medium" to "Medium", "full" to "Full").forEach { (k, label) ->
                                ProChip(t(label), selected = AnalyserThink.Prefs.length == k, onClick = { AnalyserThink.Prefs.setLength(tctx, k) }, compact = true)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(t("Commentary style"), style = MaterialTheme.typography.bodyMedium.copy(color = RamaDark, fontWeight = FontWeight.SemiBold))
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("natural" to "Natural", "arrogant" to "Arrogant", "attitude" to "Attitude", "friendly" to "Friendly").forEach { (k, label) ->
                                ProChip(t(label), selected = AnalyserThink.Prefs.tone == k, onClick = { AnalyserThink.Prefs.setTone(tctx, k) }, compact = true)
                            }
                        }
                    }
                    RamaDialogNote(t("Short: moves as notation (Nf3). Medium and Full: moves in words (Knight to f3); Full tells the whole line."))
                }

                // ── Engine: which one, how deep, how much of the phone it may use ──
                RamaDialogSection(t("Engine"))
                RamaDialogGroup {
                    // The engines (owner, oct22): the Engines page - download, delete, storage.
                    val engCtx = LocalContext.current
                    // How long an engine that plays a side thinks per move (owner, oct22).
                    RamaDialogRow(Icons.Filled.Timer, t("Engine's thinking time"), subtitle = t("Per move, when an engine plays a side")) {
                        RamaStepper(AnalyseEngines.moveSec, 1, 10, onChange = { AnalyseEngines.setMoveSec(engCtx, it) }) { "${it}s" }
                    }
                    RamaDialogDivider()
                    RamaDialogRow(Icons.Filled.Memory, t("Engine"), subtitle = t("Download, delete and add engines"), onClick = onLoadLocal) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(AnalyseEngines.ids.joinToString(", ") { AnalyseEngines.name(engCtx, it) }.ifEmpty { t("None") },
                                style = valueStyle, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 150.dp))
                            Spacer(Modifier.width(2.dp)); Icon(Icons.Filled.ChevronRight, null, tint = IosLabelTertiary, modifier = Modifier.size(20.dp))
                        }
                    }
                    RamaDialogDivider()
                    // 12 … Unlimited. The last stop is not a bigger number, it is no number at all:
                    // `go infinite`, so the engine keeps thinking about the position for as long as
                    // it is on screen. Stepped so the top stop can actually be landed on.
                    SliderBlock(t("Depth"), if (depth >= UNLIMITED_DEPTH) t("Unlimited") else "$depth", icon = Icons.Filled.Layers, lock = PlanCaps.depthLock()) {
                        Slider(
                            value = depth.toFloat(), onValueChange = { onDepth(it.roundToInt()) },
                            valueRange = 12f..UNLIMITED_DEPTH.toFloat(), steps = UNLIMITED_DEPTH - 13, colors = sl
                        )
                        Row(Modifier.fillMaxWidth()) {
                            Text("12", style = note)
                            Spacer(Modifier.weight(1f))
                            Text(t("Unlimited"), style = note)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    RamaDialogDivider()
                    // An engine with no Hash option (Leela: lc0 has none) has no such setting.
                    if (hashSupported) {
                    RamaDialogRow(Icons.Filled.Storage, t("Memory (Hash)"), onClick = { memExpanded = !memExpanded }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(hashLabel, style = valueStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.width(2.dp)); ExpandArrow(memExpanded)
                        }
                    }
                    PlanCaps.hashLock()?.let { LockLine(it) }
                    // Owner nov06: the setting said 8 GB while the engine used 2 GB (what fits in the memory free right now).
                    if (hashUsedMb in 1 until hashMb) RamaDialogNote(t("Using {0} now: that is what fits in your phone's free memory.",
                        if (hashUsedMb >= 1024) "${hashUsedMb / 1024} GB" else "$hashUsedMb MB"))
                    if (memExpanded) FlowRow(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(16, 32, 64, 128, 256, 512, 1024, 2048, 4096, 6144, 8192).forEach { mb ->
                            val tooBig = mb > deviceMaxHashMb   // beyond this device's safe RAM ceiling → greyed + disabled
                            ProChip(if (mb >= 1024) "${mb / 1024}G" else "$mb", selected = hashMb == mb, enabled = !tooBig, onClick = { onHash(mb) }, compact = true)
                        }
                    }
                    RamaDialogDivider()
                    }
                    // The cores picker is the kit's stepper. It stops at what THIS phone can run (the
                    // device keeps 2 cores for the UI); a step past the plan's cap still raises the upsell.
                    RamaDialogRow(Icons.Filled.DeveloperBoard, t("CPU cores")) {
                        RamaStepper(cpu, 1, deviceMaxCores.coerceIn(1, 8), onChange = { onCpu(it) })
                    }
                    PlanCaps.cpuLock()?.let { LockLine(it) }
                    // Device-capability line: memory options above what THIS phone can run are shown
                    // greyed-out (disabled) so the user understands those higher settings aren't for them.
                    if (deviceRamGb > 0.0) RamaDialogNote(
                        // owner nov06: the phone's REAL numbers (7.3 GB, not "8 GB") and the highest it can run
                        t("Your device: {0} GB RAM · {1} cores. Highest here: {2} hash · {3} cores. Greyed options are above what your phone can run.",
                            "%.1f".format(deviceRamGb), deviceCores,
                            if (deviceMaxHashMb >= 1024) "${deviceMaxHashMb / 1024} GB" else "$deviceMaxHashMb MB", deviceMaxCores.coerceIn(1, 8))
                    )
                }

                // (Strength / Max Mode removed - owner, oct22: cores + hash already give full strength.)

                // ── Assistance on the board ──
                RamaDialogSection(t("Assistance"))
                RamaDialogGroup {
                    ToggleRow(Icons.Filled.Feedback, t("Move Feedback"), t("Marks each move as best, good or a mistake"), moveFeedback, locked = !caps.feedback, onChange = onMoveFeedback)
                    RamaDialogDivider()
                    ToggleRow(Icons.Filled.Lightbulb, t("Suggestion Arrow"), t("Draws the engine's best move"), suggestionArrow, onChange = onSuggestion)
                    RamaDialogDivider()
                    ToggleRow(Icons.Filled.AccountTree, t("Strategy Mode"), t("Several candidate moves at once"), strategyMode, onChange = onStrategy)
                    if (strategyMode) {
                        RamaDialogDivider()
                        RamaDialogRow(Icons.Filled.NorthEast, t("Strategy arrows")) {
                            RamaStepper(strategyLines.coerceIn(1, 5), 1, 5, onChange = { onStrategyLines(it) })
                        }
                        PlanCaps.arrowLock()?.let { LockLine(it) }
                    }
                }
                Spacer(Modifier.height(4.dp))
    }
}

/**
 * A titled slider inside a pop-up group: the row's icon tile and name on the left, the current value
 * in green on the right, the slider under both — the same metrics as the kit's row, so it sits in the
 * group as one of them.
 */
@Composable
private fun SliderBlock(
    title: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    lock: String? = null, slider: @Composable () -> Unit
) {
    Row(Modifier.padding(start = 10.dp, end = 12.dp, top = 9.dp), verticalAlignment = Alignment.Top) {
        if (icon != null) {
            Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(RamaGreenAccent.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = RamaGreenAccent, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(12.dp))
        } else Spacer(Modifier.width(42.dp))
        Column(Modifier.weight(1f)) {
            Row(Modifier.heightIn(min = 30.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, color = RamaDark, fontSize = 15.sp, lineHeight = 20.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (lock != null) LockTag(lock)
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Text(value, style = MaterialTheme.typography.bodyMedium.copy(color = RamaGreenAccent, fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            slider()
        }
    }
}

/** A plan-lock tag on its own line under a pop-up row, lined up with the row's label. */
@Composable
private fun LockLine(detail: String) {
    // 44dp + the tag's own 8dp = the 52dp the kit's rows start their label at.
    Row(Modifier.padding(start = 44.dp, bottom = 9.dp)) { LockTag(detail) }
}

@Composable
private fun ExpandArrow(expanded: Boolean) {
    Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null, tint = IosLabelTertiary, modifier = Modifier.size(20.dp))
}

/** Small amber "🔒 Premium" tag shown next to an analyser control that's capped for free users. */
@Composable
private fun LockTag(detail: String) {
    Row(
        Modifier.padding(start = 8.dp).clip(RoundedCornerShape(6.dp)).background(AccentOrange.copy(alpha = 0.15f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.Lock, t("Locked"), tint = AccentOrange, modifier = Modifier.size(11.dp))
        Spacer(Modifier.width(3.dp))
        Text(detail, style = MaterialTheme.typography.labelSmall.copy(color = AccentOrange, fontWeight = FontWeight.SemiBold))
    }
}

@Composable
private fun iosSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = Color.White, checkedTrackColor = RamaGreen, checkedBorderColor = RamaGreen,
    uncheckedThumbColor = Color.White, uncheckedTrackColor = RamaGrayLight, uncheckedBorderColor = RamaGrayLight
)

@Composable
private fun ToggleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, subtitle: String,
    checked: Boolean, locked: Boolean = false, onChange: (Boolean) -> Unit
) {
    RamaDialogRow(icon, label, subtitle = subtitle, onClick = { onChange(!checked) }) {
        // Locked: a greyed switch, so the row still reads as a toggle — and the tag on the line under it.
        Switch(checked = checked && !locked, onCheckedChange = onChange, enabled = !locked, colors = iosSwitchColors())
    }
    if (locked) LockLine(t(PlanCaps.lockWord(true)))   // the only locked toggle is Move Feedback: Pro opens it
}

@Composable
private fun PasteDialog(onLoad: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    RamaDialog(title = t("Load PGN / FEN"), subtitle = t("Paste a game or a position"), icon = Icons.Filled.ContentPaste, onDismiss = onDismiss,
        primary = "Load" to { onLoad(text) }, primaryEnabled = text.isNotBlank(), secondary = "Cancel" to onDismiss) {
        // Shorter in a sideways window, so the field and both buttons are on screen together.
        OutlinedTextField(value = text, onValueChange = { text = it }, placeholder = { Text(t("Paste PGN or FEN…"), color = IosLabelSecondary) },
            shape = RoundedCornerShape(14.dp), colors = dialogFieldColors(),
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = RamaDark),
            modifier = Modifier.fillMaxWidth().height(if (isLandscape()) 96.dp else 160.dp))
    }
}

/** The text field every Analyser pop-up shares: a green focus ring on the group fill. */
@Composable
private fun dialogFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = RamaGreen, unfocusedBorderColor = IosSeparator, cursorColor = RamaGreen,
    focusedLabelColor = RamaGreenAccent, unfocusedLabelColor = IosLabelSecondary,
    focusedContainerColor = IosGroupedBg, unfocusedContainerColor = IosGroupedBg,
    focusedTextColor = RamaDark, unfocusedTextColor = RamaDark,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun GamesLibrarySheet(
    version: Int, importing: Boolean,
    onLoad: (String) -> Unit, onUpload: () -> Unit, onImportUrl: (String) -> Unit,
    onDelete: (Int) -> Unit, onDeleteMany: (Set<Int>) -> Unit, onClearAll: () -> Unit, onDismiss: () -> Unit
) {
    var arr by remember { mutableStateOf(org.json.JSONArray()) }
    var libReady by remember { mutableStateOf(false) }
    LaunchedEffect(version) { arr = withContext(Dispatchers.IO) { AppSettings.savedGamesArray() }; libReady = true }
    var url by remember { mutableStateOf("") }
    var selectMode by remember { mutableStateOf(false) }
    var selected by remember(version) { mutableStateOf(setOf<Int>()) }
    var confirmDeleteAll by remember { mutableStateOf(false) }
    var confirmDeleteSel by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val landscape = isLandscape()
    val fieldShape = RoundedCornerShape(14.dp)
    // The sheet in two arrangements from the same three parts: upright they stack (controls, list,
    // Close); sideways the controls stand on the left and the list takes the right, so the list is
    // not squeezed into the strip a 360dp-tall window has left under the controls.
    val controls: @Composable ColumnScope.() -> Unit = {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                Text(t("All Games PGN"), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, color = RamaDark), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (arr.length() > 0) TextButton(onClick = { selectMode = !selectMode; selected = emptySet() }) {
                    Text(if (selectMode) t("Done") else t("Select"), color = RamaGreenAccent, fontWeight = FontWeight.SemiBold)
                }
                Button(onClick = onUpload, shape = RoundedCornerShape(999.dp), contentPadding = PaddingValues(horizontal = 16.dp),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RamaGreen, contentColor = Color.White), modifier = Modifier.heightIn(min = 44.dp)) {
                    Icon(Icons.Filled.UploadFile, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(t("Upload"), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(8.dp))
            // Import games from a lichess / chess.com study, chapter or game URL.
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = url, onValueChange = { url = it },
                    placeholder = { Text(t("lichess study or game URL"), maxLines = 1, overflow = TextOverflow.Ellipsis, color = IosLabelSecondary) },
                    singleLine = true, shape = fieldShape, enabled = !importing,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RamaGreen, unfocusedBorderColor = IosSeparator, cursorColor = RamaGreen, focusedLabelColor = RamaGreen,
                        focusedContainerColor = IosCard, unfocusedContainerColor = IosCard, disabledContainerColor = IosCard,
                        focusedTextColor = RamaDark, unfocusedTextColor = RamaDark,
                    ),
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { if (url.isNotBlank()) { onImportUrl(url.trim()); url = "" } },
                    enabled = url.isNotBlank() && !importing, shape = fieldShape,
                    contentPadding = PaddingValues(horizontal = 14.dp), modifier = Modifier.height(52.dp),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RamaGreen, contentColor = Color.White, disabledContainerColor = IosFill, disabledContentColor = IosLabelSecondary)
                ) { Icon(Icons.Filled.CloudDownload, t("Import from URL"), modifier = Modifier.size(20.dp)) }
            }
            // Loading bar while a file/URL import is running.
            if (importing) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t("Loading PGN…"), style = MaterialTheme.typography.labelMedium.copy(color = RamaDark)); Spacer(Modifier.width(10.dp))
                    LinearProgressIndicator(modifier = Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)), color = RamaGreen, trackColor = IosFill)
                }
            }
            // Selection action bar.
            if (selectMode && arr.length() > 0) {
                Spacer(Modifier.height(4.dp))
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { selected = if (selected.size == arr.length()) emptySet() else (0 until arr.length()).toSet() }) {
                        Text(if (selected.size == arr.length()) t("Clear all") else t("Select all"), color = RamaGreenAccent, fontWeight = FontWeight.SemiBold)
                    }
                    Row {
                        TextButton(onClick = { if (selected.isNotEmpty()) confirmDeleteSel = true }, enabled = selected.isNotEmpty()) {
                            Text(t("Delete ({0})", selected.size), color = if (selected.isNotEmpty()) RamaRed else IosLabelSecondary, fontWeight = FontWeight.SemiBold)
                        }
                        TextButton(onClick = { confirmDeleteAll = true }) { Text(t("Delete all"), color = RamaRed, fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
    }
    val gameList: @Composable (Modifier) -> Unit = { listMod ->
            if (libReady && arr.length() == 0) Text(t("No games yet. Upload a .pgn file, paste a study/game URL, or use the menu → Save Game."), style = MaterialTheme.typography.bodyMedium.copy(color = IosLabelSecondary, lineHeight = 20.sp), modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp))
            else LazyColumn(listMod) {
                items(arr.length()) { i ->
                    val o = arr.optJSONObject(i)
                    if (o != null) {
                        val label = o.optString("label"); val date = o.optString("date"); val json = o.optString("tree")
                        val isSel = i in selected
                        val rowShape = RoundedCornerShape(14.dp)
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(rowShape)
                                .background(if (isSel) RamaGreenTint else IosCard)
                                .border(1.dp, if (isSel) RamaGreen.copy(alpha = 0.55f) else IosSeparator.copy(alpha = 0.6f), rowShape)
                                .clickable {
                                    if (selectMode) selected = if (isSel) selected - i else selected + i
                                    else onLoad(json)
                                }
                                .heightIn(min = 52.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (selectMode) Checkbox(checked = isSel, onCheckedChange = { selected = if (it) selected + i else selected - i }, colors = CheckboxDefaults.colors(checkedColor = RamaGreen))
                            Column(Modifier.weight(1f).padding(horizontal = if (selectMode) 0.dp else 14.dp, vertical = 8.dp)) {
                                Text(label, style = MaterialTheme.typography.bodyMedium.copy(color = RamaDark, fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (date.isNotEmpty()) Text(date, style = MaterialTheme.typography.labelSmall.copy(color = IosLabelSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (!selectMode) IconButton(onClick = { onDelete(i) }, modifier = Modifier.size(44.dp)) { Icon(Icons.Filled.DeleteOutline, t("Delete"), tint = RamaRed, modifier = Modifier.size(20.dp)) }
                        }
                    }
                }
            }
    }
    val closeButton: @Composable () -> Unit = {
        RamaDialogQuietButton(t("Close"), onClick = onDismiss, modifier = Modifier.fillMaxWidth())
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = sheetState, containerColor = IosGroupedBg,
        dragHandle = { BottomSheetDefaults.DragHandle(color = IosLabelTertiary) },
    ) {
        if (landscape) {
            Row(Modifier.fillMaxWidth().fillMaxHeight(0.94f).padding(horizontal = 16.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                    controls()
                    Spacer(Modifier.height(10.dp)); closeButton()
                    Spacer(Modifier.height(10.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1.15f).fillMaxHeight()) {
                    gameList(Modifier.fillMaxSize())
                }
            }
        } else {
            Column(Modifier.fillMaxWidth().fillMaxHeight(0.94f).padding(horizontal = 16.dp)) {
                controls()
                Spacer(Modifier.height(10.dp))
                gameList(Modifier.weight(1f))
                Spacer(Modifier.height(8.dp)); closeButton()
                Spacer(Modifier.height(10.dp))
            }
        }
    }
    if (confirmDeleteSel) RamaConfirmDialog(
        title = t("Delete {0} game(s)?", selected.size), message = t("This can't be undone."),
        confirmLabel = t("Delete"), destructive = true, icon = Icons.Filled.DeleteOutline,
        onConfirm = { onDeleteMany(selected); selected = emptySet(); selectMode = false; confirmDeleteSel = false },
        onDismiss = { confirmDeleteSel = false },
    )
    if (confirmDeleteAll) RamaConfirmDialog(
        title = t("Delete ALL games?"), message = t("Every saved game will be removed. This can't be undone."),
        confirmLabel = t("Delete all"), destructive = true, icon = Icons.Filled.DeleteOutline,
        onConfirm = { onClearAll(); selected = emptySet(); selectMode = false; confirmDeleteAll = false },
        onDismiss = { confirmDeleteAll = false },
    )
}

/** Reads a .pgn file (possibly many games) and saves each into the library. Returns games added. */
private fun importPgnFile(context: android.content.Context, uri: Uri): Int {
    return try {
        val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: return 0
        savePgnText(text)
    } catch (_: Exception) { 0 }
}

/** Saves every game found in a PGN blob into the library. Returns games added. */
private fun savePgnText(text: String): Int {
    var count = 0
    // Capped: every save rewrites the whole library, so a huge file must not run thousands of rewrites.
    for (gameText in splitPgnGames(text).take(300)) {
        val g = ChessGame()
        if (!g.loadPgnOrFen(gameText)) continue
        val tree = GameTree()
        for (m in g.moveHistory) tree.play(m.from, m.to, m.promotion)
        // Copy any [White]/[Black]/[Event]/[Date]/[Result] headers into the tree.
        for (h in listOf("White", "Black", "Event", "Date", "Result")) {
            Regex("\\[$h\\s+\"([^\"]*)\"\\]").find(gameText)?.groupValues?.get(1)?.let { if (it.isNotBlank()) tree.headers[h] = it }
        }
        val label = "${tree.headers["White"] ?: "White"} vs ${tree.headers["Black"] ?: "Black"}"
        AppSettings.saveGameFull(label, tree.toJson()); count++
    }
    return count
}

/** Fetches a PGN from a lichess/chess.com study/chapter/game URL (or a direct .pgn link) and saves the games. */
private fun importPgnFromUrl(rawUrl: String): Int {
    return try {
        val u = rawUrl.trim()
        if (u.isEmpty()) return 0
        val pgnUrl = normalizePgnUrl(u)
        var text = fetchUrlText(pgnUrl)
        // Fall back to the original URL if the transformed one returned nothing usable.
        if (!text.contains("[Event") && pgnUrl != u) text = fetchUrlText(u)
        if (!text.contains("[")) 0 else savePgnText(text)
    } catch (_: Exception) { 0 }
}

/** Turn a lichess/chess.com page URL into the matching PGN export endpoint. */
private fun normalizePgnUrl(u: String): String {
    if (u.endsWith(".pgn")) return u
    val noQuery = u.substringBefore("?").trimEnd('/')
    return when {
        // lichess study/chapter -> the WHOLE study as PGN via the API (all chapters/games).
        noQuery.contains("lichess.org/study/") -> {
            val sid = noQuery.substringAfter("lichess.org/study/").substringBefore("/").take(8)
            "https://lichess.org/api/study/$sid.pgn"
        }
        // lichess game -> /game/export/<id>
        Regex("lichess\\.org/[A-Za-z0-9]{8}").containsMatchIn(noQuery) -> {
            val id = noQuery.substringAfter("lichess.org/").take(8)
            "https://lichess.org/game/export/$id"
        }
        // chess.com archived game -> public PGN via their callback (best-effort).
        Regex("chess\\.com/game/live/\\d+").containsMatchIn(noQuery) -> {
            val id = noQuery.substringAfterLast("/")
            "https://www.chess.com/callback/live/game/$id"
        }
        else -> noQuery
    }
}

/** Simple blocking GET that returns the body text (empty string on any failure). Call off the main thread. */
private fun fetchUrlText(url: String): String {
    val conn = jcompat.net.URL(url).openConnection() as jcompat.net.HttpURLConnection
    return try {
        conn.connectTimeout = 12000; conn.readTimeout = 12000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("Accept", "application/x-chess-pgn, text/plain, */*")
        conn.setRequestProperty("User-Agent", "RamaChess/1.0")
        if (conn.responseCode in 200..299) conn.inputStream.bufferedReader().use { it.readText() } else ""
    } catch (_: Exception) { "" } finally { conn.disconnect() }
}

private fun splitPgnGames(text: String): List<String> {
    // Split before each game's first header tag; a new game starts at an [Event after a blank line.
    val parts = Regex("(?=\\n\\s*\\[Event )").split("\n" + text.trim())
    return parts.map { it.trim() }.filter { it.isNotEmpty() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EngineVsEngineDialog(
    white: String, black: String,
    onWhite: (String) -> Unit, onBlack: (String) -> Unit,
    isLocked: (String) -> Boolean,
    deviceCores: Int, deviceRamGb: Double,
    scanning: Boolean, scannedEngine: String?, onScan: () -> Unit,
    onStart: () -> Unit, onDismiss: () -> Unit
) {
    // Free: Stockfish 19 + Lucy. Others show 🔒 and trigger the premium upsell when tapped.
    val engines = listOf(com.ramachess.app.engine.EngineStore.MAIN_ENGINE_NAME, "Lucy", "Alfa", "TitanX", "Stockfish 19 Lite", "Chess Queen")
        .filter { it != "Stockfish 19 Lite" || !com.ramachess.app.engine.EngineStore.onlyEngine }   // iOS port: no Lite
    fun chipLabel(e: String): String {
        val base = e
        return base + if (isLocked(e)) " 🔒" else ""
    }
    // Device-tuned settings (mirror the EvE loop): conservative so any phone runs it smoothly.
    val eveThreads = (deviceCores / 3).coerceIn(1, 2)
    val eveHash = if (deviceRamGb >= 6.0) 128 else if (deviceRamGb >= 3.5) 64 else 32
    RamaDialog(title = t("Engine vs Engine"), subtitle = t("Two engines play on from this position"), icon = Icons.Filled.SmartToy, onDismiss = onDismiss,
        primary = "Start" to onStart, secondary = "Cancel" to onDismiss, maxWidth = 520.dp) {
                RamaDialogSection(t("White Engine"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    engines.forEach { ProChip(chipLabel(it), selected = white == it, onClick = { onWhite(it) }, compact = true) }
                }
                Spacer(Modifier.height(6.dp))
                RamaDialogSection(t("Black Engine"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    engines.forEach { ProChip(chipLabel(it), selected = black == it, onClick = { onBlack(it) }, compact = true) }
                }
                Spacer(Modifier.height(12.dp))
                // CPU/Hash are auto-tuned to the device (no manual sliders) so EvE runs smoothly and
                // never overloads the phone — the old per-side high settings could stall the game.
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(RamaGreenTint).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Tune, null, tint = RamaOnGreenTint, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(t("Auto-tuned for your device: {0} core{1} · {2}MB hash per engine ({3} cores, {4} GB RAM).", eveThreads, if (eveThreads > 1 && com.ramachess.app.i18n.I18n.code == "en") "s" else "", eveHash, deviceCores, "%.1f".format(deviceRamGb)),
                        style = MaterialTheme.typography.labelSmall.copy(color = RamaOnGreenTint, fontSize = 12.sp, lineHeight = 16.sp), modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Text(t("Both run the Stockfish 19 NNUE core from the current board position."), style = MaterialTheme.typography.labelSmall.copy(color = IosLabelSecondary, fontSize = 12.sp, lineHeight = 16.sp))
    }
}

@Composable
private fun GameDetailsDialog(headers: MutableMap<String, String>, onSave: () -> Unit, onDismiss: () -> Unit) {
    var w by remember { mutableStateOf(headers["White"] ?: "") }; var b by remember { mutableStateOf(headers["Black"] ?: "") }
    var r by remember { mutableStateOf(headers["Result"] ?: "*") }; var d by remember { mutableStateOf(headers["Date"] ?: "") }; var e by remember { mutableStateOf(headers["Event"] ?: "") }
    RamaDialog(
        title = t("Game Details"), icon = Icons.Filled.Description, onDismiss = onDismiss,
        primary = "Done" to { headers["White"] = w; headers["Black"] = b; headers["Result"] = r; headers["Date"] = d; headers["Event"] = e; onSave() },
        secondary = "Cancel" to onDismiss,
    ) {
            val fieldShape = RoundedCornerShape(14.dp)
            OutlinedTextField(w, { w = it }, label = { Text(t("White")) }, singleLine = true, shape = fieldShape, colors = dialogFieldColors(), modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(b, { b = it }, label = { Text(t("Black")) }, singleLine = true, shape = fieldShape, colors = dialogFieldColors(), modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            RamaDialogSection(t("Result"))
            // Standard PGN result tags (portable to every chess platform). "½–½" is shown but
            // stored as the standard "1/2-1/2".
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("1-0" to "1-0", "0-1" to "0-1", "1/2-1/2" to "½–½").forEach { (value, label) ->
                    ProChip(label, selected = r == value, onClick = { r = value }, modifier = Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(d, { d = it }, label = { Text(t("Date")) }, singleLine = true, shape = fieldShape, colors = dialogFieldColors(), modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(e, { e = it }, label = { Text(t("Event")) }, singleLine = true, shape = fieldShape, colors = dialogFieldColors(), modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun CommentDialog(initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    RamaDialog(
        title = t("Comment"), icon = Icons.Filled.ChatBubbleOutline, onDismiss = onDismiss,
        primary = "Save" to { onSave(text) }, secondary = "Cancel" to onDismiss,
    ) {
        OutlinedTextField(
            text, { text = it }, placeholder = { Text(t("Add a comment…"), color = IosLabelSecondary) },
            shape = RoundedCornerShape(14.dp), colors = dialogFieldColors(),
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = RamaDark),
            modifier = Modifier.fillMaxWidth().heightIn(min = if (isLandscape()) 56.dp else 96.dp),
        )
    }
}

/**
 * The promotion picker in the house look: the four pieces in the player's own piece set (the letter
 * stays under each, so the choice reads even if a set's art fails to load), Cancel under them.
 */
@Composable
private fun PromotionDialog(onPick: (Char) -> Unit, onDismiss: () -> Unit, white: Boolean = true) {
    val context = LocalContext.current
    val setId = AppSettings.pieceSetId
    RamaDialog(title = t("Promote pawn to…"), onDismiss = onDismiss, secondary = "Cancel" to onDismiss, showClose = false) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf('q' to "Q", 'r' to "R", 'b' to "B", 'n' to "N").forEach { (type, name) ->
                val shape = RoundedCornerShape(16.dp)
                Column(
                    Modifier.weight(1f).clip(shape).background(IosGroupedBg).border(1.dp, IosSeparator, shape)
                        .bounceClick { onPick(type) }.padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(context).data(PieceSets.assetUri(setId, (if (white) "w" else "b") + name)).build(),
                        contentDescription = name, contentScale = ContentScale.Fit, modifier = Modifier.size(44.dp),
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(name, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, color = IosLabelSecondary))
                }
            }
        }
    }
}

@Composable
private fun ReviewResultDialog(stats: ReviewStats, onDismiss: () -> Unit) {
    val context = LocalContext.current
    RamaDialog(title = t("Game Review"), icon = Icons.Filled.Analytics, onDismiss = onDismiss, primary = "Close" to onDismiss) {
                // Accuracy% + estimated-Elo cards intentionally hidden for launch (the numbers are
                // still computed + persisted, so re-enabling later shows them for old reviews too).
                // 3 columns: [icon + feedback name]  |  White count  |  Black count.
                val cw = androidx.compose.ui.text.style.TextAlign.Center
                val head = MaterialTheme.typography.labelSmall.copy(color = IosLabelSecondary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 12.dp, end = 6.dp, bottom = 6.dp)) {
                    Text(t("Move"), Modifier.weight(1f), style = head)
                    Text(t("White"), Modifier.width(60.dp), textAlign = cw, style = head, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(t("Black"), Modifier.width(60.dp), textAlign = cw, style = head, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                RamaDialogGroup {
                    MoveQuality.values().forEachIndexed { i, q ->
                        if (i > 0) Box(Modifier.fillMaxWidth().height(0.5.dp).padding(start = 38.dp).background(IosSeparator))
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 36.dp).padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp)) {
                            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                AsyncImage(model = ImageRequest.Builder(context).data(q.badgeAsset).build(), contentDescription = t(q.label), modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(t(q.label), color = q.color, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text("${stats.white.counts[q] ?: 0}", Modifier.width(60.dp), textAlign = cw, fontWeight = FontWeight.Bold, color = RamaDark)
                            Text("${stats.black.counts[q] ?: 0}", Modifier.width(60.dp), textAlign = cw, fontWeight = FontWeight.Bold, color = RamaDark)
                        }
                    }
                }
    }
}

@Composable
private fun ReviewHistoryDialog(onOpen: (String, ReviewStats, org.json.JSONObject) -> Unit, onDismiss: () -> Unit) {
    // The pop-up itself (cards, delete one / select many, Undo) lives in ui/review/ReviewHistorySheet.kt.
    com.ramachess.app.ui.review.ReviewHistorySheet(
        onOpen = { o -> onOpen(o.optString("tree"), reviewStatsFromJson(o), o) },
        onDismiss = onDismiss,
    )
}

/** One row of the Analyse "More" / "Options" sheet. */
private class SheetItem(val icon: androidx.compose.ui.graphics.vector.ImageVector, val label: String, val subtitle: String? = null, val action: () -> Unit)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OptionsListSheet(title: String, onDismiss: () -> Unit, items: List<SheetItem>, primaryItem: Pair<String, () -> Unit>? = null) {
    // A bottom sheet on the grouped background: a bold title, one neutral card of icon rows, and the
    // green primary action under it. Replaces the centred dialog with emoji labels.
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = sheetState, containerColor = IosGroupedBg,
        dragHandle = { BottomSheetDefaults.DragHandle(color = IosLabelTertiary) }
    ) {
        // The body scrolls: seven rows and a button are taller than a sideways phone (360dp), and
        // without this the last rows and the green button were simply unreachable there. Sideways the
        // rows also stand in two columns, so most of the list is on screen without scrolling at all.
        val landscape = isLandscape()
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding().verticalScroll(rememberScrollState())) {
            Text(title, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, color = RamaDark, fontSize = if (landscape) 20.sp else 24.sp),
                modifier = Modifier.padding(start = 6.dp, bottom = if (landscape) 6.dp else 10.dp))
            val shape = RoundedCornerShape(20.dp)
            if (landscape && items.size > 3) {
                val half = (items.size + 1) / 2
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(items.take(half), items.drop(half)).forEach { column ->
                        Column(Modifier.weight(1f).proCard(shape, IosCard)) {
                            column.forEachIndexed { i, item ->
                                ProRow(item.icon, item.label, subtitle = item.subtitle, onClick = item.action)
                                if (i < column.size - 1) ProRowDivider()
                            }
                        }
                    }
                }
            } else Column(Modifier.fillMaxWidth().proCard(shape, IosCard)) {
                items.forEachIndexed { i, item ->
                    ProRow(item.icon, item.label, subtitle = item.subtitle, onClick = item.action)
                    if (i < items.size - 1) ProRowDivider()
                }
            }
            primaryItem?.let { (label, action) ->
                Spacer(Modifier.height(if (landscape) 10.dp else 14.dp))
                val btn = RoundedCornerShape(999.dp)
                Box(
                    Modifier.fillMaxWidth().heightIn(min = if (landscape) 46.dp else 52.dp).proGradient(RamaGreen, btn).proRim(btn).bounceClick(onClick = action),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.SmartToy, null, tint = Color.White, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(label, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Spacer(Modifier.height(if (landscape) 12.dp else 20.dp))
        }
    }
}


/** Another engine running beside the main one (owner, oct22): its own lines, play/stop and minus. */
@Composable
internal fun ExtraEnginePanel(
    id: String, fen: String, depth: Int, maxLines: Int, accent: Color, onBest: (String?) -> Unit, onTapEngine: () -> Unit, badge: String? = null,
    running: Boolean = true, onRunning: (Boolean) -> Unit = {},
    onStopPlaying: () -> Unit = {},
    onPlayLine: (String) -> Unit, onUpsell: () -> Unit, onRemove: () -> Unit,
    /** the first move of every line it shows, best first (arrows for its "+" lines, nov06) */
    onMoves: (List<String>) -> Unit = {},
    onLines: (List<StockfishEngine.EngineLine>) -> Unit = {},
    thinkOn: Boolean = false, thinkLeft: Int? = null, onThink: (() -> Unit)? = null,
    /** iOS: make this engine the one on top (only that one runs on iPhone). */
    onMakeMain: () -> Unit = {},
) {
    val ctx = LocalContext.current
    // owner dec05: every panel runs its own engine at the same time (iOS too - each engine has its own input/output)
    val single = false
    @Suppress("NAME_SHADOWING") val running = running && !single
    val eng = remember(id) { StockfishEngine.forEngine(ctx, id) }
    var lineCount by remember(id) { mutableIntStateOf(1) }
    val lines by eng.lines.collectAsState()
    val analyzed by eng.analyzedFen.collectAsState()
    val d by eng.depth.collectAsState()
    val status by eng.status.collectAsState()
    // owner dec05 "app crashed after loading many engines": every engine lives inside the app, so ALL of them share one
    // memory budget (a quarter of the RAM, at most 2 GB): the other engines get half of it between them, and fewer
    // threads when there are many (each one its own hash used to be up to 512 MB - 8 engines = iOS kills the app).
    val engineCount = AnalyseEngines.ids.size.coerceAtLeast(2)
    val shareMb = remember(engineCount) {
        val budget = com.ramachess.platform.platformMaxHashMb() / 2
        (budget / (engineCount - 1)).coerceIn(16, 512).takeHighestOneBit()
    }
    val extraThreads = if (engineCount > 3) 1 else 2
    LaunchedEffect(eng, PlanCaps.engine.hashMb, shareMb) { if (!single) eng.capHashMb(minOf(PlanCaps.engine.hashMb, shareMb)) }   // the plan's Memory cap and the shared budget
    LaunchedEffect(fen, running, lineCount, depth, status, extraThreads) {
        if (single) return@LaunchedEffect   // the shared engine belongs to the top panel
        if (running) eng.analyze(fen, if (depth >= UNLIMITED_DEPTH) StockfishEngine.INFINITE_DEPTH else depth, lineCount, extraThreads)
        else eng.stopAnalysis()
    }
    val mpvOk by eng.multiPv.collectAsState()
    // No MultiPV in this engine (Koivisto, Igel, Seer, Alexandria, Viridithas): its other lines are made by
    // evaluating the next candidate moves with a second copy of the SAME engine (owner, oct22).
    val extraLines = rememberEmulatedLines(id, fen, if (running && !mpvOk) lineCount else 1,
        lines.minByOrNull { it.multipv }?.takeIf { analyzed == fen })
    DisposableEffect(id) { onDispose { if (!single) eng.stopAnalysis(); onBest(null) } }
    // Its best move goes on the board as an arrow in its own colour.
    LaunchedEffect(lines, analyzed, running) {
        onBest(if (running && analyzed == fen) lines.minByOrNull { it.multipv }?.pvUci?.firstOrNull() else null)
    }
    // The lines it shows, for a screen that wants the eval / thinking of this engine (Opening Explorer).
    val shownLines = if (running && analyzed == fen) (if (mpvOk) lines else lines.take(1) + extraLines) else emptyList()
    LaunchedEffect(shownLines) { onLines(shownLines) }
    LaunchedEffect(shownLines, lineCount) {
        onMoves(shownLines.sortedBy { it.multipv }.take(lineCount).mapNotNull { it.pvUci.firstOrNull() })
    }
    DisposableEffect(id) { onDispose { onMoves(emptyList()) } }
    val name = AnalyseEngines.name(ctx, id)
    EnginePanel(
        title = t("{0} · d{1}", name, if (running) "${d.coerceAtLeast(0)}" else if (depth >= UNLIMITED_DEPTH) "∞" else "$depth"),
        lines = if (running && analyzed == fen) (if (mpvOk) lines else lines.take(1) + extraLines) else emptyList(),
        lineCount = lineCount, baseFen = fen,
        onChangeLines = { dd -> val nv = (lineCount + dd).coerceIn(1, 5); if (nv > maxLines) onUpsell() else lineCount = nv },
        onPlayLine = onPlayLine,
        analysing = running,
        statusText = when (status) {
            StockfishEngine.Status.INITIALIZING -> t("Starting engine…")
            StockfishEngine.Status.FAILED -> t("Engine unavailable")
            StockfishEngine.Status.READY -> if (single) t("One engine at a time on iPhone · ▶ to use it")
                else if (!running) t("Tap ▶ to evaluate") else t("Analysing…")
        },
        onToggle = { if (badge != null) onStopPlaying() else if (single) onMakeMain() else onRunning(!running) },
        playing = badge != null,
        onRemove = { if (!single) eng.stopAnalysis(); onRemove() },
        accent = accent, multiPv = true, spec = com.ramachess.app.engine.EngineStore.spec(AnalyseEngines.runs(ctx, id)),
        onTapEngine = onTapEngine, badge = badge,
        thinkOn = thinkOn, thinkLeft = thinkLeft, onThink = onThink,
    )
}

/** "+ Add engine" under the engine panels: the installed engines not running yet; more on the Engines page. */
@Composable
internal fun AddEngineRow(onAdd: (String) -> Unit, onRemove: (String) -> Unit, onOpenEngines: () -> Unit) {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    // Two equal pills under the engine cards: add one more engine, or open the Engines page.
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        EngineBarPill(Icons.Filled.AddCircleOutline, t("Add engine"), Modifier.weight(1f)) { open = true }
        EngineBarPill(Icons.Filled.Tune, t("Manage engines"), Modifier.weight(1f), onClick = onOpenEngines)
    }
    if (open) EngineChooser(onAdd = onAdd, onRemove = onRemove, onOpenEngines = { open = false; onOpenEngines() }, onDismiss = { open = false })
}


@Composable
private fun EngineBarPill(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier.heightIn(min = 40.dp).clip(shape).background(IosCard).border(1.dp, IosSeparator, shape).clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(RamaGreen.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = RamaGreenAccent, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(6.dp))
        // Two lines, not "Manage en…", when the pane is narrow (landscape tablet, QA oct22).
        Text(label, color = RamaDark, fontSize = 14.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f, fill = false))
    }
}


/**
 * The engines window (owner, oct22): every downloaded engine with its picture, name and strength.
 * The ones already analysing carry their colour and a Remove button; the others an Add button.
 */
@Composable
private fun EngineChooser(onAdd: (String) -> Unit, onRemove: (String) -> Unit, onOpenEngines: () -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val ver by com.ramachess.app.engine.EngineStore.version.collectAsState()
    // One row per program that can run (Stockfish 19 stands for its Lite until its brain is downloaded).
    val all = remember(ver) {
        val seen = HashSet<String>()
        (listOf("sf19") + com.ramachess.app.engine.EngineStore.installed(ctx).map { it.id })
            .filter { seen.add(AnalyseEngines.runs(ctx, it)) }
    }
    val active = AnalyseEngines.ids.toList()
    RamaDialog(title = t("Engines"), subtitle = t("Add or remove engines for the analysis"), icon = Icons.Filled.Memory,
        onDismiss = onDismiss, primary = "Done" to onDismiss, maxWidth = 480.dp) {
        all.forEach { id ->
            val spec = com.ramachess.app.engine.EngineStore.spec(AnalyseEngines.runs(ctx, id)) ?: return@forEach
            val place = active.indexOfFirst { AnalyseEngines.runs(ctx, it) == spec.id }
            val on = place >= 0
            val shape = RoundedCornerShape(14.dp)
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(shape).background(if (on) engineColor(place).copy(alpha = 0.10f) else IosFill)
                .border(1.dp, if (on) engineColor(place).copy(alpha = 0.6f) else Color.Transparent, shape).padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                EngineAvatar(spec, 40.dp, if (on) engineColor(place) else (if (spec.female) Color(0xFFE0479E) else Color(0xFF2F7BFF)))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(spec.name, color = RamaDark, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (on) t("Analysing · engine {0}", "${place + 1}") else t("{0} Elo", "${spec.elo}"),
                        color = if (on) engineColor(place) else IosLabelSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                val pill = RoundedCornerShape(10.dp)
                if (on) Row(Modifier.heightIn(min = 34.dp).clip(pill).border(1.dp, RamaRed.copy(alpha = 0.5f), pill).clickable { onRemove(active[place]) }
                    .padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Remove, null, tint = RamaRed, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp))
                    Text(t("Remove"), color = RamaRed, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                } else if (com.ramachess.app.data.EnginePlan.engineLocked(spec.id)) Row(Modifier.heightIn(min = 34.dp).clip(pill).background(PremiumGold.copy(alpha = 0.18f))
                    .clickable { onAdd(id) }.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Lock, null, tint = PremiumGold, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp))
                    Text(com.ramachess.app.data.EnginePlan.lockWord(spec.id), color = PremiumGold, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                } else Row(Modifier.heightIn(min = 34.dp).clip(pill).background(RamaGreen).clickable { onAdd(id) }
                    .padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Add, null, tint = Color.White, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp))
                    Text(t("Add"), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        if (AnalyseEngines.limit() != null) Text(com.ramachess.app.data.EnginePlan.atOnceMessage(),
            color = IosLabelSecondary, fontSize = 12.sp)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onOpenEngines).padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Icon(Icons.Filled.CloudDownload, null, tint = RamaGreenAccent, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
            Text(t("Download more engines"), color = RamaGreenAccent, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        }
    }
}


/** Which engine card is being dragged, how far, and how tall a card is (shared by all the cards). */
private class EngineDrag {
    var idx by mutableIntStateOf(-1)
    var dy by mutableFloatStateOf(0f)
    var h by mutableIntStateOf(1)
    var zoneTop by mutableFloatStateOf(-1f)
    var zoneBottom by mutableFloatStateOf(-1f)
    var over by mutableStateOf(false)
    /** Where the dragged card would land if it were let go now. */
    fun target(count: Int) = if (idx < 0) -1 else (idx + kotlin.math.round(dy / h).toInt()).coerceIn(0, count - 1)
}

/**
 * An engine card that can be moved (owner, oct22): long-press it, then drag UP or DOWN - the other cards
 * slide out of its way as it passes them - and let go to drop it there (the one on top is the main
 * engine: eval bar, arrows, Thinking). Push it LEFT or RIGHT to remove it.
 */
@Composable
private fun EngineDragCard(index: Int, count: Int, drag: EngineDrag, onMove: (Int) -> Unit, onRemove: () -> Unit, content: @Composable () -> Unit) {
    var dx by remember { mutableFloatStateOf(0f) }
    var h by remember { mutableIntStateOf(1) }
    var w by remember { mutableIntStateOf(1) }
    var top by remember { mutableFloatStateOf(0f) }
    val idx by rememberUpdatedState(index)
    val cnt by rememberUpdatedState(count)
    val move by rememberUpdatedState(onMove)
    val remove by rememberUpdatedState(onRemove)
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val dragging = drag.idx == index
    // A card the dragged one has passed slides one place up (dragging down) or down (dragging up).
    val target = if (drag.over) drag.idx else drag.target(count)
    val shift = when {
        drag.idx < 0 || dragging -> 0f
        index in (drag.idx + 1)..target -> -drag.h.toFloat()
        index in target until drag.idx -> drag.h.toFloat()
        else -> 0f
    }
    val slide by androidx.compose.animation.core.animateFloatAsState(shift, androidx.compose.animation.core.tween(180), label = "engineSlide")
    Box(
        Modifier.fillMaxWidth()
            .onSizeChanged { h = it.height.coerceAtLeast(1); w = it.width.coerceAtLeast(1) }
            .onGloballyPositioned { c -> top = c.positionInRoot().y }
            .zIndex(if (dragging) 1f else 0f)
            .graphicsLayer {
                if (dragging) {
                    translationX = dx; translationY = drag.dy
                    scaleX = 1.03f; scaleY = 1.03f; shadowElevation = 18f
                    alpha = 1f - (kotlin.math.abs(dx) / w).coerceIn(0f, 0.6f)
                } else translationY = if (drag.idx < 0) 0f else slide
            }
            .pointerInput(Unit) {
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        drag.idx = idx; drag.dy = 0f; drag.h = h; dx = 0f
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    },
                    onDragEnd = {
                        val ax = kotlin.math.abs(dx); val ay = kotlin.math.abs(drag.dy)
                        val to = drag.target(cnt)
                        val onZone = drag.over
                        drag.idx = -1; drag.dy = 0f; dx = 0f; drag.over = false
                        if (onZone || (ax > w * 0.35f && ax > ay)) remove() else if (to >= 0 && to != idx) move(to)
                    },
                    onDragCancel = { drag.idx = -1; drag.dy = 0f; dx = 0f; drag.over = false },
                    onDrag = { change, amount ->
                        change.consume(); dx += amount.x; drag.dy += amount.y
                        val centre = top + drag.dy + h / 2f
                        drag.over = drag.zoneTop >= 0 && centre in drag.zoneTop..drag.zoneBottom
                    },
                )
            }
    ) { content() }
}


/** "White" / "Black" when this engine plays that side (shown on its card). */
private fun sideBadge(players: Map<PieceColor, String>, id: String, ctx: android.content.Context): String? =
    players.entries.firstOrNull { it.value == id }?.let { if (it.key == PieceColor.WHITE) t("White") else t("Black") }


/**
 * The extra lines of an engine that has no MultiPV (oct22). A small Stockfish Lite suggests the next best
 * candidate moves; a second copy of the SAME engine evaluates the position after each one, so every line
 * is that engine's own judgement. [best] = the engine's own first line (left out of the candidates).
 */
@Composable
private fun rememberEmulatedLines(id: String, fen: String, want: Int, best: StockfishEngine.EngineLine?): List<StockfishEngine.EngineLine> {
    // iOS (dec05): the helper copies are the shared engine itself there - their one-shot searches interrupted the
    // main search every time its best move changed (endless restarts = heat). No emulated lines on iPhone.
    if (com.ramachess.platform.platformLinksEngines) return emptyList()
    val ctx = LocalContext.current
    var out by remember(id) { mutableStateOf(listOf<StockfishEngine.EngineLine>()) }
    val bestMove = best?.pvUci?.firstOrNull()
    // Settle once the engine's own line has some depth, then refresh when its best move changes.
    val ready = best != null && best.depth >= 8
    LaunchedEffect(id, fen, want, bestMove, ready) {
        out = emptyList()
        if (want <= 1 || !ready || bestMove == null) return@LaunchedEffect
        kotlinx.coroutines.delay(400)
        val cand = StockfishEngine.helper(ctx, "sf19lite", "cand#lite")
        val alt = StockfishEngine.helper(ctx, id, "$id#alt")
        val moves = cand.evalLinesOnce(fen, 12, (want + 1).coerceAtMost(5)).map { it.first }.filter { it != bestMove && it.length >= 4 }.take(want - 1)
        val acc = ArrayList<StockfishEngine.EngineLine>()
        for ((k, uci) in moves.withIndex()) {
            val g = ChessGame().apply { loadFen(fen) }
            val f = Square.fromAlgebraic(uci.take(2)) ?: continue; val t = Square.fromAlgebraic(uci.substring(2, 4)) ?: continue
            if (!g.makeMove(f, t, uci.getOrNull(4))) continue
            val r = alt.evalLinesOnce(g.getFen(), 12, 1).firstOrNull() ?: continue
            val ev = r.second
            val text = when { ev >= 99 -> "M+"; ev <= -99 -> "-M"; else -> (if (ev >= 0) "+" else "") + String.format(jcompat.util.Locale.US, "%.2f", ev) }
            acc += StockfishEngine.EngineLine(k + 2, if (kotlin.math.abs(ev) >= 99) null else (ev * 100).toInt(),
                if (ev >= 99) 1 else if (ev <= -99) -1 else null, 12, text, listOf(uci, r.first))
            out = acc.toList()
        }
    }
    DisposableEffect(id) { onDispose { StockfishEngine.releaseEngine("$id#alt") } }
    return out
}

/** The main engine's live output as one value (nov03, see [analyserLiveFlow]). */
private data class AnalyserLive(val lines: List<StockfishEngine.EngineLine>, val fen: String?, val eval: String, val depth: Int) {
    companion object {
        fun of(e: StockfishEngine) = AnalyserLive(e.lines.value, e.analyzedFen.value, e.evaluation.value, e.depth.value)
    }
}

/**
 * Lines + analysed FEN + eval + depth, at most one update per 80 ms (nov03 recomposition storm): the first
 * value at once, then the newest one after each pause - never an old one, and the last one always arrives.
 */
private fun analyserLiveFlow(e: StockfishEngine): kotlinx.coroutines.flow.Flow<AnalyserLive> =
    kotlinx.coroutines.flow.combine(e.lines, e.analyzedFen, e.evaluation, e.depth) { l, f, ev, d -> AnalyserLive(l, f, ev, d) }
        .conflate()
        .transform { emit(it); delay(80) }
