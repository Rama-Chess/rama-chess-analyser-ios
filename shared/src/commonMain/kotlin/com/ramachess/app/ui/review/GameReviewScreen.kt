package com.ramachess.app.ui.review

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.ramachess.app.R
import com.ramachess.app.data.SessionManager
import com.ramachess.app.engine.ChessGame
import com.ramachess.app.engine.EvalScale
import com.ramachess.app.engine.MoveQuality
import com.ramachess.app.engine.SoundManager
import com.ramachess.app.engine.StockfishEngine
import com.ramachess.app.engine.Square
import com.ramachess.app.engine.review.AdvancedStats
import com.ramachess.app.engine.review.EloFit
import com.ramachess.app.engine.review.GameReport
import com.ramachess.app.engine.review.PosEval
import com.ramachess.app.engine.review.ReviewCoach
import com.ramachess.app.engine.review.ReviewGrader
import com.ramachess.app.engine.review.ReviewPgn
import com.ramachess.app.engine.review.ReviewedMove
import com.ramachess.app.engine.review.SkillDetector
import com.ramachess.app.engine.review.SkillHit
import com.ramachess.app.engine.review.SkillStore
import com.ramachess.app.engine.review.Skills
import com.ramachess.app.engine.review.StatArea
import com.ramachess.app.engine.review.StatRow
import com.ramachess.app.i18n.t
import com.ramachess.app.ui.components.AnalyserThink
import com.ramachess.app.ui.components.BoardArrow
import com.ramachess.app.ui.components.ChessBoardAuto
import com.ramachess.app.ui.components.isLandscape
import com.ramachess.app.ui.screens.EvalBar
import com.ramachess.app.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import jcompat.lang.format

/*
 * Game Review v2 (owner, nov03: "match what Chess.com really shows" - same features, layout and flow, our own
 * art, colours, coach and words).
 *   SUMMARY : coach bubble, graph with coloured key-move dots, players + avatars, accuracy, "Skills +N",
 *             the grade table (Good / Book / Inaccuracy behind an arrow), game rating, Advanced Stats,
 *             New game, Start Review.
 *   STEP    : coach bubble (grade icon + "<move> is an inaccuracy" + eval), Explain / Best / Next, grade badge
 *             on the board, best-move arrow, move table with grade + piece icons, mini graph, play controls,
 *             Skills / Share.
 *   EXPLAIN : the engine's idea as a side line in the move table, < > through it, "Got it!" returns.
 *   SKILLS / SHARE / STATS : the extra pages.
 */

internal enum class Stage { SUMMARY, STEP, FINAL, SKILLS, SHARE, STATS }

/** Ready-made skills / stats (screenshot tests); null = worked out from the report as usual. */
internal class ReviewPreset(
    val hits: List<SkillHit>, val skillRes: SkillStore.GameResult?, val progress: Map<String, Int>,
    val stats: Pair<List<StatRow>, List<StatRow>>?,
)

/** The Rama move-feedback icons (GradeBadge.kt). */
fun reviewBadge(q: MoveQuality): String = gradeAsset(q)

fun reviewColor(q: MoveQuality): Color = reviewColor(q, appIsDark)

/** Grades worth an icon in the move table (the quiet good ones stay plain, like the big sites). */
private val NOTABLE = setOf(MoveQuality.BRILLIANT, MoveQuality.GREAT, MoveQuality.BOOK, MoveQuality.INACCURACY,
    MoveQuality.MISTAKE, MoveQuality.MISSED_WIN, MoveQuality.BLUNDER)

/** Which side is the app's user: "You" / the profile name, else the side that is not a bot or engine, else White. */
fun reviewMySide(white: String, black: String): Boolean {
    val mine = setOfNotNull("you", t("You").lowercase(), SessionManager.displayName?.trim()?.lowercase()?.takeIf { it.isNotEmpty() })
    if (white.trim().lowercase() in mine) return true
    if (black.trim().lowercase() in mine) return false
    val bot = Regex("(?i)stockfish|leela|lc0|komodo|engine|bot|\\bai\\b|computer|rama")
    if (bot.containsMatchIn(black) && !bot.containsMatchIn(white)) return true
    if (bot.containsMatchIn(white) && !bot.containsMatchIn(black)) return false
    return true
}

@Composable
fun GameReviewDialog(
    report: GameReport,
    startAt: Int? = null,
    tryMove: suspend (String) -> PosEval?,
    onClose: (Int) -> Unit,
    onNewGame: (() -> Unit)? = null,
    reviewsLeft: Int? = null,
    /** Make Video from the review (owner, nov03): the move shown now (-1 = the start / the summary). */
    onMakeVideo: ((Int) -> Unit)? = null,
    /** Explain = the Analyser's Thinking (owner nov05): the engine's top lines of a position, as the Analyser asks them. */
    thinkLines: (suspend (String) -> List<StockfishEngine.EngineLine>)? = null,
) {
    Dialog(onDismissRequest = { onClose(-1) }, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false, dismissOnBackPress = false)) {
        Surface(Modifier.fillMaxSize(), color = IosGroupedBg) {
            GameReviewScreen(report, startAt, tryMove, onClose, onNewGame, reviewsLeft, onMakeVideo, thinkLines)
        }
    }
}

@Composable
fun GameReviewScreen(
    report: GameReport,
    startAt: Int? = null,
    tryMove: suspend (String) -> PosEval?,
    onClose: (Int) -> Unit,
    onNewGame: (() -> Unit)? = null,
    reviewsLeft: Int? = null,
    onMakeVideo: ((Int) -> Unit)? = null,
    thinkLines: (suspend (String) -> List<StockfishEngine.EngineLine>)? = null,
) = GameReviewContent(report, startAt, tryMove, onClose, onNewGame, reviewsLeft, onMakeVideo = onMakeVideo, thinkLines = thinkLines)

@Composable
internal fun GameReviewContent(
    report: GameReport,
    startAt: Int? = null,
    tryMove: suspend (String) -> PosEval?,
    onClose: (Int) -> Unit,
    onNewGame: (() -> Unit)? = null,
    reviewsLeft: Int? = null,
    initialStage: Stage? = null,
    preset: ReviewPreset? = null,
    onMakeVideo: ((Int) -> Unit)? = null,
    /** Screenshot tests: open the step page already in Explain (any value = Explain on). */
    initialExplain: Int? = null,
    thinkLines: (suspend (String) -> List<StockfishEngine.EngineLine>)? = null,
) {
    var stage by remember { mutableStateOf(initialStage ?: if (startAt != null) Stage.STEP else Stage.SUMMARY) }
    var backTo by remember { mutableStateOf(Stage.SUMMARY) }
    var idx by remember { mutableIntStateOf(startAt ?: -1) }   // -1 = start position
    val mySide = remember(report) { reviewMySide(report.game.white, report.game.black) }

    // Skills of this game (once into the lifetime tree) + Advanced Stats, worked out off the main thread.
    var hits by remember(report) { mutableStateOf(preset?.hits ?: emptyList()) }
    var skillRes by remember(report) { mutableStateOf(preset?.skillRes) }
    var progress by remember { mutableStateOf(preset?.progress ?: SkillStore.progress()) }
    var stats by remember(report) { mutableStateOf(preset?.stats) }
    LaunchedEffect(report) {
        if (preset != null) return@LaunchedEffect
        withContext(Dispatchers.Default) {
            stats = runCatching { AdvancedStats.of(report, true) to AdvancedStats.of(report, false) }.getOrNull()
            val h = runCatching { SkillDetector.detect(report, mySide) }.getOrDefault(emptyList())
            val res = runCatching { SkillStore.addGame(SkillStore.gameKey(report.game), SkillDetector.gains(h)) }.getOrNull()
            hits = h; skillRes = res; progress = SkillStore.progress()
        }
    }
    fun open(s: Stage) { backTo = if (stage in setOf(Stage.SKILLS, Stage.SHARE, Stage.STATS)) backTo else stage; stage = s }

    // Leaving the review asks first (owner nov03): "Do you want to go back? It will remove your analysis." Yes / No.
    // The phone's Back and the top bar's back / close do it on the summary, the step pages (also in Explain / Retry)
    // and the final page; the extra pages (Skills, Share, Stats) just go back to the page they came from.
    var leave by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler {
        when (stage) {
            Stage.SKILLS, Stage.SHARE, Stage.STATS -> stage = backTo
            else -> leave = true
        }
    }
    if (leave) ReviewLeaveDialog(onYes = { leave = false; onClose(idx) }, onNo = { leave = false })
    Column(Modifier.fillMaxSize().reviewSystemBars()) {
        TopBar(
            title = when (stage) { Stage.SKILLS -> t("Skills"); Stage.SHARE -> t("Share"); Stage.STATS -> t("Advanced Stats"); else -> t("Game Review") },
            onBack = when (stage) {
                Stage.SUMMARY -> null
                Stage.SKILLS, Stage.SHARE, Stage.STATS -> ({ stage = backTo })
                else -> ({ leave = true })
            },
            onClose = { leave = true },
            onMakeVideo = onMakeVideo?.let { mv -> { mv(if (stage == Stage.STEP) idx else -1) } },
        )
        when (stage) {
            Stage.SUMMARY -> SummaryPage(report, mySide, skillRes, stats, reviewsLeft, onNewGame,
                onOpen = { i -> idx = i; stage = Stage.STEP }, onStart = { idx = -1; stage = Stage.STEP },
                onSkills = { open(Stage.SKILLS) }, onStats = { open(Stage.STATS) })
            Stage.STEP -> StepPage(report, idx, mySide, hits, onIdx = { idx = it }, tryMove = tryMove, onFinish = { stage = Stage.FINAL },
                onSkills = { open(Stage.SKILLS) }, onShare = { open(Stage.SHARE) }, onSummary = { stage = Stage.SUMMARY },
                startExplain = initialExplain, thinkLines = thinkLines)
            Stage.FINAL -> FinalPage(report,
                onSummary = { stage = Stage.SUMMARY },
                onKeyAgain = { report.keyMoments.firstOrNull()?.let { idx = it }; stage = Stage.STEP },
                onShare = { open(Stage.SHARE) },
                onClose = { leave = true })
            Stage.SKILLS -> SkillsPage(progress, skillRes?.gains ?: emptyMap(), skillRes?.points)
            Stage.SHARE -> SharePage(report)
            Stage.STATS -> StatsPage(report, stats)
        }
    }
}

@Composable
private fun TopBar(title: String, onBack: (() -> Unit)?, onClose: () -> Unit, onMakeVideo: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, t("Back"), tint = RamaDark) }
        else Spacer(Modifier.width(48.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            if (onBack == null) {
                Box(Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).background(RamaGreen), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Insights, null, tint = Color.White, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(8.dp))
            }
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = RamaDark, fontSize = 18.sp))
        }
        // Make Video (owner, nov03): this game straight into the video editor; Back returns to this review
        if (onMakeVideo != null) IconButton(onClick = onMakeVideo) { Icon(Icons.Filled.Movie, t("Make Video"), tint = RamaGreen) }
        IconButton(onClick = onClose) { Icon(Icons.Filled.Close, t("Close"), tint = IosLabelSecondary) }
    }
}

// ═══════════════════════════════════════════════════════════════════ summary

private val COL = 84.dp
private val MID = 40.dp

@Composable
internal fun SummaryPage(
    report: GameReport, mySide: Boolean, skillRes: SkillStore.GameResult?, stats: Pair<List<StatRow>, List<StatRow>>?,
    reviewsLeft: Int?, onNewGame: (() -> Unit)?, onOpen: (Int) -> Unit, onStart: () -> Unit, onSkills: () -> Unit, onStats: () -> Unit,
) {
    val landscape = isLandscape()
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = RV.page)
                .padding(top = 4.dp, bottom = 96.dp).then(if (landscape) Modifier.widthIn(max = 640.dp).align(Alignment.TopCenter) else Modifier),
            verticalArrangement = Arrangement.spacedBy(RV.gap),
        ) {
            CoachBubble(null, null, ReviewCoach.summary(report), null, maxBody = 140.dp)
            // the game as one picture
            RCard {
                EvalGraph(report, current = null, onPick = onOpen, modifier = Modifier.fillMaxWidth().height(88.dp))
            }
            // owner nov03: this game's estimated rating for White and Black, with their photo and name - always shown
            GameRatingCard(report, mySide)
            // players, accuracy, game rating
            RCard {
                Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(t("Players"), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, color = RamaDark, fontSize = 15.sp))
                    PlayerHead(report.game.white, isWhite = true, isMe = mySide)
                    Spacer(Modifier.width(MID))
                    PlayerHead(report.game.black, isWhite = false, isMe = !mySide)
                }
                Row3(t("Accuracy"), { ScoreTile("${report.white.accuracy}", white = true, big = true) }, { ResultMid(report) },
                    { ScoreTile("${report.black.accuracy}", white = false, big = true) }, height = 60.dp)
                ResultCaption(report)
                Spacer(Modifier.height(4.dp))
            }
            // the grade table: icon in the middle column, the quieter rows behind "Show all"
            RCard {
                SectionLabel(t("Moves"), Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp))
                val hidden = setOf(MoveQuality.GOOD, MoveQuality.BOOK, MoveQuality.INACCURACY)
                ReviewGrader.TABLE_ORDER.filter { expanded || it !in hidden }.forEach { q ->
                    val w = report.white.counts[q] ?: 0; val b = report.black.counts[q] ?: 0
                    Row3(t(q.label), { CountText(w, q) }, { Badge(q, 24) }, { CountText(b, q) }, height = RV.rowH, labelWeight = FontWeight.Medium)
                }
                Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (expanded) t("Show less") else t("Show all grades"), color = IosLabelSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Icon(if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null, tint = IosLabelSecondary, modifier = Modifier.size(20.dp))
                }
            }
            // skills earned + advanced stats
            RCard {
                Row(Modifier.fillMaxWidth().clickable(onClick = onSkills).padding(start = 16.dp, end = 8.dp).height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(t("Skills"), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, color = RamaDark, fontSize = 15.sp))
                    val pts = skillRes?.points
                    val txt = when { skillRes == null -> "…"; pts!! > 0 -> "+$pts"; else -> "0" }
                    val chip: @Composable () -> Unit = {
                        Text(txt, color = RamaGreenAccent, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(RamaGreenTint).padding(horizontal = 12.dp, vertical = 3.dp))
                    }
                    Box(Modifier.width(COL), contentAlignment = Alignment.Center) { if (mySide) chip() }
                    Box(Modifier.width(MID), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(26.dp).clip(CircleShape).background(PremiumGold), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.MilitaryTech, t("Skills"), tint = Color.White, modifier = Modifier.size(17.dp))
                        }
                    }
                    Box(Modifier.width(COL), contentAlignment = Alignment.Center) { if (!mySide) chip() }
                }
                HairLine()
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel(t("Advanced Stats"), Modifier.weight(1f))
                    TextButton(onClick = onStats, contentPadding = PaddingValues(horizontal = 12.dp)) {
                        Text(t("View all"), color = RamaGreenAccent, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Icon(Icons.Filled.ChevronRight, null, tint = RamaGreenAccent, modifier = Modifier.size(18.dp))
                    }
                }
                val rowsW = stats?.first; val rowsB = stats?.second
                listOf(StatArea.OPENING, StatArea.TACTICS, StatArea.STRATEGY).forEach { area ->
                    val gw = rowsW?.firstOrNull { it.area == area }?.grade
                    val gb = rowsB?.firstOrNull { it.area == area }?.grade
                    Row3(t(area.label), { if (gw != null) Badge(gw, 24) else Text("–", color = IosLabelSecondary) }, null,
                        { if (gb != null) Badge(gb, 24) else Text("–", color = IosLabelSecondary) }, height = 40.dp, labelWeight = FontWeight.Medium,
                        onClick = onStats)
                }
                Spacer(Modifier.height(8.dp))
            }
            if (reviewsLeft != null) Text(t("Reviews left today: {0}", reviewsLeft), style = MaterialTheme.typography.labelMedium.copy(color = IosLabelSecondary),
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        // pinned actions over a soft fade, like a sheet's footer
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(20.dp).background(Brush.verticalGradient(listOf(Color.Transparent, IosGroupedBg))))
            Row(Modifier.fillMaxWidth().background(IosGroupedBg).padding(start = RV.page, end = RV.page, bottom = 12.dp)
                .then(if (landscape) Modifier.widthIn(max = 640.dp) else Modifier),
                horizontalArrangement = Arrangement.spacedBy(RV.gap), verticalAlignment = Alignment.CenterVertically) {
                if (onNewGame != null) OutlinedButton(onClick = onNewGame, shape = RoundedCornerShape(14.dp), border = androidx.compose.foundation.BorderStroke(1.dp, IosSeparator),
                    contentPadding = PaddingValues(horizontal = 8.dp), modifier = Modifier.weight(1f).height(52.dp)) {
                    Icon(Icons.Filled.Add, null, tint = RamaDark, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(6.dp))
                    Text(t("New game"), color = RamaDark, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = onStart,
                    colors = ButtonDefaults.buttonColors(containerColor = RamaGreen, contentColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(if (onNewGame != null) 1.5f else 1f).height(52.dp),
                ) { Text(t("Start Review"), fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1) }
            }
        }
    }
}

private fun rating(r: Int) = if (r > 0) "$r" else "–"

@Composable
private fun Row3(
    label: String, w: @Composable () -> Unit, mid: (@Composable () -> Unit)?, b: @Composable () -> Unit,
    height: Dp = 44.dp, labelWeight: FontWeight = FontWeight.SemiBold, onClick: (() -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(start = 16.dp, end = 8.dp).height(height), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = labelWeight, color = RamaDark, fontSize = 15.sp))
        Box(Modifier.width(COL), contentAlignment = Alignment.Center) { w() }
        Box(Modifier.width(MID), contentAlignment = Alignment.Center) { mid?.invoke() }
        Box(Modifier.width(COL), contentAlignment = Alignment.Center) { b() }
    }
}

@Composable
private fun CountText(n: Int, q: MoveQuality) {
    Text("$n", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = if (n > 0) reviewTone(q) else IosLabelSecondary.copy(alpha = 0.5f))
}

/** A player's head: avatar above the name, the user's own marked with a green ring. */
@Composable
private fun PlayerHead(name: String, isWhite: Boolean, isMe: Boolean) {
    Column(Modifier.width(COL), horizontalAlignment = Alignment.CenterHorizontally) {
        PlayerAvatar(name, isWhite, isMe, 48.dp)
        Spacer(Modifier.height(6.dp))
        Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold, color = RamaDark, fontSize = 13.sp))
    }
}

@Composable
internal fun PlayerAvatar(name: String, isWhite: Boolean, isMe: Boolean, size: Dp) {
    val photo = ReviewPlayers.rememberPhoto(name, isWhite, isMe)   // me / online profile / bot portrait (nov03), else initials
    val shape = RoundedCornerShape(size * 0.24f)
    Box(Modifier.size(size).clip(shape).background(if (isWhite) Color(0xFFF1F1F3) else Color(0xFF3A3A3E))
        .border(if (isMe) 2.dp else 1.dp, if (isMe) RamaGreen else IosSeparator, shape), contentAlignment = Alignment.Center) {
        val ini = name.trim().split(Regex("[\\s_]+")).filter { it.isNotEmpty() }.take(2).joinToString("") { it.take(1).uppercase() }.ifEmpty { "?" }
        Text(ini, fontWeight = FontWeight.ExtraBold, fontSize = (size.value * 0.34f).sp, color = if (isWhite) Color(0xFF1C1C1E) else Color.White)
        if (photo != null) AsyncImage(model = ImageRequest.Builder(LocalContext.current).data(photo).build(), contentDescription = name,
            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) = RCard(content = content)

@Composable
private fun Badge(q: MoveQuality, size: Int = 20) = GradeBadge(q, size.dp)

// ═══════════════════════════════════════════════════════════════════ the graph

/** The whole game as one picture: white area = White's chances. Dots = key moments; tap = jump there. */
@Composable
private fun EvalGraph(report: GameReport, current: Int?, onPick: (Int) -> Unit, modifier: Modifier) {
    val evals = report.game.evals
    val n = evals.size
    val key = report.keyMoments
    val dark = LocalDarkTheme.current
    val top = if (dark) Color(0xFF2A2A2E) else Color(0xFF3A3A3E)
    val ring = IosCard
    Canvas(modifier.clip(RoundedCornerShape(12.dp)).pointerInput(report) {
        detectTapGestures { p ->
            if (n < 2) return@detectTapGestures
            val pos = ((p.x / size.width) * (n - 1)).let { kotlin.math.round(it).toInt() }.coerceIn(1, n - 1)
            val near = key.minByOrNull { kotlin.math.abs(it + 1 - pos) }?.takeIf { kotlin.math.abs(it + 1 - pos) <= maxOf(1, n / 40) }
            onPick(near ?: (pos - 1))
        }
    }) {
        drawRect(top)
        if (n < 2) return@Canvas
        val w = size.width; val h = size.height
        fun x(i: Int) = w * i / (n - 1)
        fun y(i: Int) = h * (1f - ReviewGrader.scoreWhite(evals[i]).toFloat())
        val path = Path().apply {
            moveTo(0f, h)
            for (i in 0 until n) lineTo(x(i), y(i))
            lineTo(w, h); close()
        }
        drawPath(path, Color(0xFFEDEDF0))
        drawLine(Color(0x55888888), Offset(0f, h / 2), Offset(w, h / 2), 1.dp.toPx())
        current?.let { c -> val cx = x((c + 1).coerceIn(0, n - 1)); drawLine(RamaGreen, Offset(cx, 0f), Offset(cx, h), 2.dp.toPx()) }
        val r = (if (h < 50.dp.toPx()) 3f else 4f).dp.toPx()
        for (i in key) {
            val q = report.moves[i].quality
            val px = x(i + 1).coerceIn(r + 1, w - r - 1); val py = y(i + 1).coerceIn(r + 1, h - r - 1)
            drawCircle(ring, r + 1.5f.dp.toPx(), Offset(px, py))
            drawCircle(reviewColor(q, dark), r, Offset(px, py))
        }
    }
}

// ═══════════════════════════════════════════════════════════════════ step by step

@Composable
internal fun StepPage(
    report: GameReport, idx: Int, mySide: Boolean, hits: List<SkillHit>, onIdx: (Int) -> Unit,
    tryMove: suspend (String) -> PosEval?, onFinish: () -> Unit, onSkills: () -> Unit, onShare: () -> Unit,
    onSummary: () -> Unit = {}, startExplain: Int? = null,
    thinkLines: (suspend (String) -> List<StockfishEngine.EngineLine>)? = null,
) {
    val moves = report.moves
    val scope = rememberCoroutineScope()
    val m: ReviewedMove? = moves.getOrNull(idx)
    var showBest by remember { mutableStateOf(false) }
    var flipped by remember { mutableStateOf(!mySide) }
    var animTrigger by remember { mutableIntStateOf(0) }
    var animMove by remember { mutableStateOf<Pair<Square, Square>?>(null) }
    var playing by remember { mutableStateOf(false) }
    // Explain (owner nov05: "Show thinking arrows and Commentary only exactly same as Analyser thinking"): the
    // Analyser's Thinking on the position after this move - the same engine lines, the same server art
    // (AnalyserThink.fetch: arrows, squares, words), drawn and worded the same (ThinkingWords). Nothing else.
    val ctx = LocalContext.current
    var thinkOn by remember(idx) { mutableStateOf(startExplain != null && m != null) }
    var thinkArt by remember(idx) { mutableStateOf<AnalyserThink.Art?>(null) }
    // owner nov05: "In Explain also add the best-move arrow alongside the commentary" - the engine's top move here
    var thinkBest by remember(idx) { mutableStateOf<String?>(null) }
    // owner nov05: more arrows in Explain (the YouTube arrow rules), the user picks how many (ExplainArrows)
    var thinkEngine by remember(idx) { mutableStateOf<List<StockfishEngine.EngineLine>>(emptyList()) }
    // owner dec05: free = 2 arrow lines at most; Pro keeps 1-6
    val freeArrowCap = if (com.ramachess.app.data.SessionManager.isPremium) 6 else com.ramachess.app.data.PlanCaps.FREE.arrows
    var arrowCount by remember { mutableIntStateOf(com.ramachess.app.data.AppSettings.explainArrows().coerceAtMost(freeArrowCap)) }
    var arrowUpsell by remember { mutableStateOf(false) }
    if (arrowUpsell) com.ramachess.app.ui.components.UpgradeDialog(feature = t("More arrows"), onDismiss = { arrowUpsell = false }, suggest = "max")
    LaunchedEffect(thinkOn, idx) {
        thinkArt = null
        val mv = m ?: return@LaunchedEffect
        if (!thinkOn) return@LaunchedEffect
        val fen = mv.fenAfter
        val lines = runCatching { thinkLines?.invoke(fen) }.getOrNull().orEmpty().ifEmpty { reviewLines(mv.after) }
        if (lines.isEmpty()) { toastMsg(ctx, t("No connection - try again")); thinkOn = false; return@LaunchedEffect }
        thinkBest = lines.minByOrNull { it.multipv }?.pvUci?.firstOrNull()
        thinkEngine = lines
        val reply = AnalyserThink.fetch(fen, lines, idx + 1, com.ramachess.app.ui.screens.thinkDevice(ctx))
        when {
            reply == null -> { toastMsg(ctx, t("No connection - try again")); thinkOn = false }
            reply.limited -> { toastMsg(ctx, com.ramachess.app.ui.components.BotThinkLimit.usedUpMessage(bot = false)); thinkOn = false }
            else -> thinkArt = reply.art
        }
    }
    // Retry: the position before the move, the user tries to find a better one.
    var retry by remember(idx) { mutableStateOf(false) }
    var retryFen by remember(idx) { mutableStateOf<String?>(null) }
    var retryMsg by remember(idx) { mutableStateOf<String?>(null) }
    var retryOk by remember(idx) { mutableStateOf(false) }
    var retryTries by remember(idx) { mutableIntStateOf(0) }
    var checking by remember(idx) { mutableStateOf(false) }
    var hint by remember(idx) { mutableStateOf(false) }
    var sel by remember(idx) { mutableStateOf<Square?>(null) }
    var retryLast by remember(idx) { mutableStateOf<Pair<Square, Square>?>(null) }
    LaunchedEffect(idx) { showBest = false }
    // "+1 <skill>" when the player's move shows a skill
    val toast = remember(idx, hits) { hits.filter { it.moveIndex == idx }.mapNotNull { Skills.BY_ID[it.skill] }.take(2) }

    fun go(to: Int) {
        val t2 = to.coerceIn(-1, moves.size - 1)
        if (t2 == idx) return
        if (t2 == idx + 1) moves.getOrNull(t2)?.let { mv -> sq(mv.uci)?.let { animMove = it }; sound(mv.san) }
        else if (t2 == idx - 1) m?.let { mv -> sq(mv.uci)?.let { animMove = it.second to it.first }; SoundManager.move() }
        else animMove = null
        animTrigger++
        onIdx(t2)
    }
    LaunchedEffect(playing, idx) {
        if (!playing) return@LaunchedEffect
        if (idx >= moves.size - 1) { playing = false; return@LaunchedEffect }
        delay(1300); go(idx + 1)
    }

    val badMove = m != null && m.quality in setOf(MoveQuality.INACCURACY, MoveQuality.MISTAKE, MoveQuality.BLUNDER, MoveQuality.MISSED_WIN)
    val bestDiffers = m?.bestUci != null && !ReviewGrader.sameMove(m.bestUci!!, m.uci)
    val fen = when {
        retry -> retryFen ?: m?.fenBefore ?: report.game.fens[0]
        m == null -> report.game.fens[0]
        else -> m.fenAfter
    }
    val game = remember(fen) { ChessGame().apply { loadFen(fen) } }
    val arrows = if (thinkOn) {
        // by priority: best move, the Thinking's own arrow, the reply, the alternatives, the plan (ExplainArrows)
        val lines = thinkEngine.ifEmpty { thinkBest?.let { listOf(StockfishEngine.EngineLine(1, null, null, 0, "", listOf(it))) }.orEmpty() }
        ExplainArrows.pick(lines, thinkArt?.arrows.orEmpty(), RamaGreen.copy(alpha = 0.95f), arrowCount)
    } else buildList {
        if (m != null && bestDiffers && ((!retry && (showBest || badMove)) || (retry && retryOk))) sq(m.bestUci!!)?.let { add(BoardArrow(it.first, it.second, RamaGreen.copy(alpha = 0.85f))) }
    }
    val badges = if (!thinkOn && !retry && m != null) sq(m.uci)?.let { mapOf(it.second to reviewBadge(m.quality)) } ?: emptyMap() else emptyMap()
    val highlights = if (thinkOn) remember(m?.fenAfter) { m?.let { ExplainArrows.hanging(it.fenAfter) }.orEmpty() } + thinkArt?.squares.orEmpty() else buildMap<Square, Color> {
        if (retry && hint && m?.bestUci != null) sq(m.bestUci!!)?.let { put(it.first, RamaGreen.copy(alpha = 0.45f)) }
        sel?.let { put(it, Color(0x5534C759)) }
    }
    val lastMove = when {
        retry -> if (retryFen != null) retryLast else null
        else -> m?.uci?.let { sq(it) }
    }
    val evalHere = if (retry) m?.before else m?.after ?: report.game.evals.firstOrNull()

    fun attempt(from: Square, to: Square) {
        val mv = m ?: return
        if (retryOk || checking) return
        val g = ChessGame().apply { loadFen(mv.fenBefore) }
        val promo = if (g.getPiece(from)?.type == 'p' && (to.rank == 0 || to.rank == 7)) 'q' else null
        if (!g.makeMove(from, to, promo)) { sel = null; return }
        val uci = from.algebraic + to.algebraic + (promo ?: "")
        val san = g.moveHistory.lastOrNull()?.san ?: uci
        sound(san); sel = null
        animMove = from to to; animTrigger++
        retryFen = g.getFen(); retryLast = from to to
        retryTries++
        if (ReviewGrader.sameMove(uci, mv.uci)) {
            retryMsg = t("That is the move from the game. Try a different one.")
            scope.launch { delay(900); retryFen = null; animMove = null; animTrigger++ }
            return
        }
        if (mv.bestUci != null && ReviewGrader.sameMove(uci, mv.bestUci!!)) {
            retryOk = true; retryMsg = t("Correct! {0} is the best move.", san); SoundManager.confirmation(); return
        }
        checking = true; retryMsg = t("Checking {0}…", san)
        scope.launch {
            val e = runCatching { tryMove(g.getFen()) }.getOrNull()
            checking = false
            val score = ReviewGrader.forSide(ReviewGrader.scoreWhite(e), mv.white)
            val loss = (mv.scoreBefore - score).coerceAtLeast(0.0)
            if (e != null && loss <= 0.02) {
                retryOk = true; retryMsg = t("Well found! {0} is just as good.", san); SoundManager.confirmation()
            } else {
                val q = ReviewGrader.baseGrade(loss, false)
                retryMsg = if (e == null) t("Could not check that move. Try again.") else t("{0} would be {1} too. Try again.", san, t(q.label).lowercase())
                SoundManager.error()
                delay(1100); retryFen = null; animMove = null; animTrigger++
            }
        }
    }
    val landscape = isLandscape()
    // the coach card keeps one height on every move (the board never jumps); long words scroll inside it
    val bubbleH = (if (landscape) 128.dp else 142.dp) * maxOf(1f, androidx.compose.ui.platform.LocalDensity.current.fontScale).coerceAtMost(1.3f)
    val board: @Composable (Dp) -> Unit = { side ->
        Box {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val ev = evalHere
                val mateW = ev?.mate?.takeIf { it != 0 } ?: ev?.cp?.let { if (it >= PosEval.MATED_CP) 1 else if (it <= -PosEval.MATED_CP) -1 else null }
                EvalBar(EvalScale.whitePercent(ReviewGrader.scoreToCp(ev) / 100.0), "", flipped, mateW, Modifier.width(10.dp).height(side))
                Spacer(Modifier.width(6.dp))
                ChessBoardAuto(
                    game = game, flipped = flipped,
                    selectedSquare = if (retry) sel else null,
                    legalMoves = if (retry && sel != null) game.getLegalMoves(sel!!) else emptyList(),
                    lastMove = lastMove, arrows = arrows, highlights = highlights, badges = badges,
                    animTrigger = animTrigger, animMove = animMove,
                    onDragMove = { f, tt -> if (retry) attempt(f, tt) },
                    onSquareClick = { s ->
                        if (!retry || retryOk) return@ChessBoardAuto
                        val cur = sel
                        if (cur != null && s in game.getLegalMoves(cur)) attempt(cur, s)
                        else sel = game.getPiece(s)?.takeIf { it.color == game.turn }?.let { s }
                    },
                    modifier = Modifier.size(side),
                )
            }
        }
    }
    // "+1 Forks" when this move shows a skill - in the coach card, never over the board (owner nov03)
    val skillChips: @Composable () -> Unit = {
        toast.forEach { sk ->
            Row(Modifier.clip(RoundedCornerShape(20.dp)).background(RamaGreenTint).padding(start = 3.dp, end = 10.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically) {
                SkillIcon(sk, true, Modifier.size(20.dp)); Spacer(Modifier.width(4.dp))
                Text("+1 " + t(sk.label), color = RamaGreenAccent, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
            }
        }
    }

    val bubble: @Composable () -> Unit = {
        when {
            // the Analyser's own Thinking words box (same look, same copy button); long words scroll inside
            thinkOn -> Box(Modifier.fillMaxWidth().height(bubbleH).verticalScroll(rememberScrollState())) {
                com.ramachess.app.ui.screens.ThinkingWords(thinkArt?.text?.takeIf { it.isNotBlank() } ?: t("Thinking…"), copyable = thinkArt != null)
            }
            retry && m != null -> CoachBubble(null, null, retryMsg ?: t("Find a better move for {0}.", if (m.white) t("White") else t("Black")), null,
                highlight = retryOk, fixedHeight = bubbleH)
            m == null -> CoachBubble(null, null, ReviewCoach.start(report), null, fixedHeight = bubbleH)
            else -> {
                val text = remember(m, showBest) {
                    val bestLine = if (showBest && bestDiffers) ReviewCoach.lineSan(m.fenBefore, m.before?.pv ?: emptyList()) else ""
                    ReviewCoach.explain(m, report.game.opening) +
                        (if (bestLine.isNotBlank()) "\n" + t("Best line: {0}", bestLine) + "  (" + ReviewGrader.evalText(m.before) + ")" else "")
                }
                val retryChip = badMove && bestDiffers
                CoachBubble(m.quality, ReviewCoach.headline(m), text, ReviewGrader.evalText(m.after), fixedHeight = bubbleH,
                    extra = if (retryChip || toast.isNotEmpty()) ({
                        Row(Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            if (retryChip) Row(Modifier.clip(RoundedCornerShape(50)).background(RamaGreenTint).clickable {
                                retry = true; retryFen = null; retryOk = false; retryTries = 0; hint = false; sel = null; playing = false
                                retryMsg = t("Find a better move for {0}.", if (m.white) t("White") else t("Black")); animMove = null; animTrigger++
                            }.padding(start = 8.dp, end = 12.dp, top = 3.dp, bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Refresh, null, tint = RamaGreenAccent, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp))
                                Text(t("Retry this move"), color = RamaGreenAccent, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
                            }
                            skillChips()
                        }
                    }) else null)
            }
        }
    }

    val buttons: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            when {
                thinkOn -> {
                    // "Arrows 1 | 2 | 3 | 4 | 6" - how many arrows Explain draws, saved (owner nov05)
                    Row(Modifier.align(Alignment.CenterVertically), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(t("Arrows"), fontSize = 12.sp, color = IosLabelSecondary, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        ExplainArrows.CHOICES.forEach { n ->
                            val on = n == arrowCount
                            Box(Modifier.size(28.dp).clip(CircleShape).background(if (on) RamaGreen else RamaGreenTint)
                                .clickable { if (n > freeArrowCap) arrowUpsell = true else { arrowCount = n; com.ramachess.app.data.AppSettings.setExplainArrows(n) } },
                                contentAlignment = Alignment.Center) {
                                Text("$n", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else RamaGreenAccent)
                            }
                        }
                    }
                    Action(Icons.Filled.Check, t("Got it!"), Modifier.weight(1f), primary = true) { thinkOn = false }
                }
                retry && m != null -> {
                    if (!retryOk) {
                        Action(Icons.Filled.Lightbulb, t("Hint"), Modifier.weight(1f), enabled = !hint) { hint = true }
                        Action(Icons.Filled.Visibility, t("Show answer"), Modifier.weight(1f), enabled = retryTries > 0 || hint) {
                            retryOk = true; retryFen = null; retryMsg = t("The best move was {0}.", ReviewCoach.bestSan(m) ?: "")
                        }
                        Action(Icons.Filled.Close, t("Cancel"), Modifier.weight(1f)) { retry = false; retryFen = null; retryMsg = null }
                    } else Action(Icons.Filled.Check, t("Continue"), Modifier.weight(1f), primary = true) { retry = false; retryFen = null; go(idx + 1) }
                }
                else -> {
                    Action(Icons.Filled.Lightbulb, t("Explain"), Modifier.weight(1f), enabled = m != null) {
                        playing = false; showBest = false; thinkOn = true
                    }
                    Action(Icons.Filled.Lightbulb, if (showBest) t("Hide best") else t("Best"), Modifier.weight(1f), enabled = m != null && bestDiffers) { showBest = !showBest }
                    if (idx >= moves.size - 1) Action(Icons.Filled.Flag, t("Finish"), Modifier.weight(1f), primary = true) { playing = false; onFinish() }
                    else Action(Icons.Filled.ArrowForward, t("Next"), Modifier.weight(1f), primary = true) { go(idx + 1) }
                }
            }
        }
    }

    val controls: @Composable () -> Unit = {
        val free = !thinkOn && !retry
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Ctl(Icons.Filled.FirstPage, Modifier.weight(1f), free && idx >= 0) { playing = false; go(-1) }
            Ctl(Icons.Filled.ChevronLeft, Modifier.weight(1f), free && idx >= 0) { playing = false; go(idx - 1) }
            Ctl(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, Modifier.weight(1f), free && idx < moves.size - 1) { playing = !playing }
            Ctl(Icons.Filled.ChevronRight, Modifier.weight(1f), free && idx < moves.size - 1) { playing = false; go(idx + 1) }
            Ctl(Icons.Filled.LastPage, Modifier.weight(1f), free && idx < moves.size - 1) { playing = false; go(moves.size - 1) }
        }
    }
    val footer: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().height(36.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            FootLink(Icons.Filled.Analytics, t("Summary"), onSummary)
            FootLink(Icons.Filled.MilitaryTech, t("Skills"), onSkills)
            FootLink(Icons.Filled.Share, t("Share"), onShare)
            FootLink(Icons.Filled.SwapVert, t("Flip board")) { flipped = !flipped }
        }
    }
    val table: @Composable (Modifier) -> Unit = { mod ->
        MoveTable(report, idx, mod) { i -> if (!thinkOn && !retry) { playing = false; go(i) } }
    }

    if (landscape) {
        Row(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 4.dp)) {
            BoxWithConstraints(Modifier.fillMaxHeight().weight(1f), contentAlignment = Alignment.Center) {
                board(minOf(maxHeight, maxWidth - 18.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                bubble()
                buttons()
                table(Modifier.weight(1f).fillMaxWidth())
                EvalGraph(report, current = idx, onPick = { if (!thinkOn) go(it) }, modifier = Modifier.fillMaxWidth().height(36.dp))
                controls()
                footer()
            }
        }
    } else {
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
            // Every row under the board has a FIXED height (coach card, buttons, graph, controls, footer), so the board
            // is sized from what is really left and the page can never run past the bottom (owner nov03: "still
            // cropped while reviewing" - a long coach text or the Retry chip used to push the controls off the screen).
            val fixed = bubbleH + 44.dp + 28.dp + 44.dp + 36.dp + 6.dp * 6 + MIN_TABLE
            val side = minOf(maxWidth - 16.dp, maxHeight - fixed).coerceAtLeast(140.dp)
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { board(side) }
                bubble()
                buttons()
                table(Modifier.weight(1f).fillMaxWidth())
                EvalGraph(report, current = idx, onPick = { if (!thinkOn) go(it) }, modifier = Modifier.fillMaxWidth().height(28.dp))
                controls()
                footer()
            }
        }
    }
}

/**
 * "Game rating" (owner nov03): what this one game was worth in Elo for each side - the player's real photo (ReviewPlayers:
 * Rama Chess profile / bot portrait / initials), the name and a big "≈ 1450" from EloFit v2 (with the opponent's
 * rating when it is known). Under it "± 116" when the opponent rating was known, else "rough estimate". Always shown.
 */
@Composable
internal fun GameRatingCard(report: GameReport, mySide: Boolean) {
    RCard {
        Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Insights, null, tint = RamaGreenAccent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            SectionLabel(t("Game rating"), Modifier.weight(1f))
            Text(t("Elo performance in this game"), color = IosLabelSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp), verticalAlignment = Alignment.Top) {
            RatingSide(report.game.white, report.white, isWhite = true, isMe = mySide, modifier = Modifier.weight(1f))
            Box(Modifier.padding(top = 8.dp).width(1.dp).height(112.dp).background(IosSeparator.copy(alpha = 0.7f)))
            RatingSide(report.game.black, report.black, isWhite = false, isMe = !mySide, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun RatingSide(name: String, s: com.ramachess.app.engine.review.SideReport, isWhite: Boolean, isMe: Boolean, modifier: Modifier) {
    Column(modifier.padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        PlayerAvatar(name, isWhite, isMe, 56.dp)
        Spacer(Modifier.height(6.dp))
        Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold, color = RamaDark, fontSize = 14.sp))
        Text(if (s.rating > 0) "≈ ${s.rating}" else "≈ –", fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, color = RamaDark, maxLines = 1)
        val sub = if (!s.ratingEstimate && s.ratingMargin > 0) "± ${s.ratingMargin}" else t("rough estimate")
        Text(sub, fontSize = 12.sp, color = IosLabelSecondary, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** "1-0" / "0-1" / "½-½" (owner nov05: the result with the accuracy, like chess.com), or null when the game did not end. */
internal fun resultText(result: String): String? = when (result.trim()) {
    "1-0" -> "1-0"; "0-1" -> "0-1"; "1/2-1/2", "½-½" -> "½-½"; else -> null
}

/** Who won and how: the PGN's Termination when it says it ("Pirimquluz won on time"), else from the result + last move. */
internal fun resultCaption(report: GameReport): String? {
    val g = report.game
    val res = resultText(g.result) ?: return null
    val winner = when (res) { "1-0" -> g.white; "0-1" -> g.black; else -> null }
    val term = g.termination?.trim().orEmpty()
    val low = term.lowercase()
    val lastMate = g.sans.lastOrNull()?.endsWith("#") == true
    // chess.com writes a whole sentence ("X won on time", "Game drawn by repetition") - show it as it is
    if (low.contains(" won ") || low.startsWith("game drawn") || low.contains("drawn by")) return term
    return when {
        winner == null -> when {
            low.contains("stalemate") -> t("Draw by stalemate")
            low.contains("repetition") -> t("Draw by repetition")
            low.contains("insufficient") -> t("Draw by insufficient material")
            low.contains("agree") -> t("Draw by agreement")
            low.contains("50") || low.contains("fifty") -> t("Draw by the 50-move rule")
            else -> t("Draw")
        }
        lastMate -> t("{0} won by checkmate", winner)
        low.contains("time") -> t("{0} won on time", winner)
        low.contains("abandon") -> t("{0} won - game abandoned", winner)
        low.contains("resign") || low == "normal" -> t("{0} won by resignation", winner)
        else -> t("{0} won", winner)
    }
}

/** The result between the two accuracy boxes. */
@Composable
private fun ResultMid(report: GameReport) {
    val r = resultText(report.game.result) ?: return
    Text(r, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = RamaDark, maxLines = 1, softWrap = false)
}

/** "Pirimquluz won on time" under the accuracy row, centred. */
@Composable
private fun ResultCaption(report: GameReport) {
    val c = resultCaption(report) ?: return
    Text(c, Modifier.fillMaxWidth().padding(horizontal = 16.dp), textAlign = TextAlign.Center, fontSize = 12.sp,
        color = IosLabelSecondary, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

/** The move list keeps at least ~2 rows under the board. */
private val MIN_TABLE = 66.dp

/** One row of the move table: move number, White's move, Black's move (index into report.moves, or -1). */
private data class TableRow(val number: Int, val w: Int, val b: Int)

// Solid figurines (the filled glyphs read as piece icons at 15 sp; the outline ones look thin).
private val FIGURINE = mapOf('N' to "♞", 'B' to "♝", 'R' to "♜", 'Q' to "♛", 'K' to "♚")

@Composable
private fun MoveTable(report: GameReport, idx: Int, modifier: Modifier, onPick: (Int) -> Unit) {
    val moves = report.moves
    val rows = remember(report) {
        val out = ArrayList<TableRow>()
        var i = 0
        while (i < moves.size) {
            val mv = moves[i]
            if (mv.white) { out.add(TableRow(mv.moveNumber, i, if (i + 1 < moves.size && !moves[i + 1].white) i + 1 else -1)); i += if (i + 1 < moves.size && !moves[i + 1].white) 2 else 1 }
            else { out.add(TableRow(mv.moveNumber, -1, i)); i++ }
        }
        out
    }
    val curRow = rows.indexOfFirst { it.w == idx || it.b == idx }
    val state = rememberLazyListState()
    LaunchedEffect(idx) { if (curRow >= 0) state.animateScrollToItem((curRow - 2).coerceAtLeast(0)) }
    val zebra = if (LocalDarkTheme.current) Color(0x08FFFFFF) else Color(0x05000000)
    val shape = RoundedCornerShape(14.dp)
    LazyColumn(state = state, modifier = modifier.clip(shape).background(IosCard).border(1.dp, cardEdge(), shape),
        contentPadding = PaddingValues(vertical = 4.dp)) {
        itemsIndexed(rows) { ri, r ->
            Column {
                Row(Modifier.fillMaxWidth().background(if (ri % 2 == 1) zebra else Color.Transparent).padding(horizontal = 8.dp, vertical = 1.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("${r.number}.", Modifier.width(36.dp).padding(start = 4.dp), color = IosLabelSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    MoveCell(moves.getOrNull(r.w), r.w == idx, Modifier.weight(1f)) { onPick(r.w) }
                    MoveCell(moves.getOrNull(r.b), r.b == idx, Modifier.weight(1f)) { onPick(r.b) }
                }
            }
        }
    }
}

@Composable
private fun MoveCell(m: ReviewedMove?, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Row(modifier.height(32.dp).padding(end = 8.dp, top = 2.dp, bottom = 2.dp).clip(shape)
        .then(if (selected) Modifier.background(RamaGreen.copy(alpha = 0.16f)).border(1.dp, RamaGreen.copy(alpha = 0.55f), shape) else Modifier)
        .then(if (m != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (m == null) { Text("…", color = IosLabelSecondary); return@Row }
        val notable = m.quality in NOTABLE && m.quality != MoveQuality.BOOK
        if (notable) { Badge(m.quality, 18); Spacer(Modifier.width(6.dp)) } else Spacer(Modifier.width(24.dp))
        val fig = FIGURINE[m.san.firstOrNull()]
        val color = if (notable) reviewTone(m.quality) else RamaDark
        if (fig != null) Text(fig, color = color.copy(alpha = if (notable) 1f else 0.8f), fontSize = 15.sp)
        Text(if (fig != null) m.san.drop(1) else m.san, color = color, fontWeight = if (selected || notable) FontWeight.Bold else FontWeight.Medium, fontSize = 14.sp, maxLines = 1)
    }
}

/** Explain without the Analyser's engine (or when it gave nothing): the review's own lines of that position. */
private fun reviewLines(e: PosEval?): List<StockfishEngine.EngineLine> {
    if (e == null || (e.pv.isEmpty() && e.best == null)) return emptyList()
    fun score(cp: Int?, mate: Int?) = when { mate != null -> if (mate >= 0) "M$mate" else "-M${-mate}"; cp != null -> "%+.2f".format(cp / 100.0); else -> "" }
    return listOfNotNull(
        StockfishEngine.EngineLine(1, e.cp, e.mate, 0, score(e.cp, e.mate), e.pv.ifEmpty { listOfNotNull(e.best) }),
        e.second?.let { StockfishEngine.EngineLine(2, e.secondCp, e.secondMate, 0, score(e.secondCp, e.secondMate), listOf(it)) },
    )
}

private fun toastMsg(ctx: android.content.Context, msg: String) = android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_SHORT).show()

private fun sq(uci: String): Pair<Square, Square>? {
    if (uci.length < 4) return null
    val f = Square.fromAlgebraic(uci.substring(0, 2)) ?: return null
    val t2 = Square.fromAlgebraic(uci.substring(2, 4)) ?: return null
    return f to t2
}

private fun sound(san: String) = SoundManager.forSan(san)   // owner nov15 order

@Composable
private fun Action(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, enabled: Boolean = true, primary: Boolean = false, onClick: () -> Unit) {
    val bg = if (primary) RamaGreen else IosCardRaised
    val fg = when { primary -> Color.White; enabled -> RamaDark; else -> IosLabelSecondary.copy(alpha = 0.45f) }
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier.height(44.dp).clip(shape).background(if (enabled) bg else IosCardRaised.copy(alpha = 0.5f))
            .then(if (!primary) Modifier.border(1.dp, cardEdge(), shape) else Modifier)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, label.ifEmpty { null }, tint = fg, modifier = Modifier.size(20.dp))
        if (label.isNotEmpty()) { Spacer(Modifier.width(6.dp)); Text(label, color = fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

@Composable
private fun Ctl(icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(modifier.height(44.dp).clip(shape).background(IosCardRaised).border(1.dp, cardEdge(), shape)
        .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = if (enabled) RamaDark else IosLabelSecondary.copy(alpha = 0.4f), modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun FootLink(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = IosLabelSecondary, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
        Text(label, color = IosLabelSecondary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    }
}

/**
 * The Rama Chess coach: our coach picture and a speech card (grade icon + headline + eval chip + why).
 * The body scrolls inside the card when it is long, so the card's corners and padding always show.
 */
@Composable
private fun CoachBubble(
    q: MoveQuality?, headline: String?, text: String, evalText: String?, highlight: Boolean = false,
    headIcon: androidx.compose.ui.graphics.vector.ImageVector? = null, headText: String? = null,
    extra: (@Composable () -> Unit)? = null, maxBody: Dp = 80.dp, fixedHeight: Dp? = null,
) {
    val dark = LocalDarkTheme.current
    val accent = if (q != null) reviewColor(q, dark) else RamaGreen
    Row(Modifier.fillMaxWidth().then(if (fixedHeight != null) Modifier.height(fixedHeight) else Modifier), verticalAlignment = Alignment.Top) {
        Image(painterResource(R.drawable.puzzle_coach), t("Rama coach"), contentScale = ContentScale.Crop,
            modifier = Modifier.size(40.dp).clip(CircleShape).background(RamaGreen).border(2.dp, accent, CircleShape))
        Spacer(Modifier.width(10.dp))
        val shape = RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 16.dp)
        Column(
            Modifier.weight(1f).then(if (fixedHeight != null) Modifier.fillMaxHeight() else Modifier).clip(shape)
                .background(if (highlight) RamaGreenTint else IosCard).border(1.dp, if (highlight) RamaGreen.copy(alpha = 0.4f) else cardEdge(), shape)
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            val head = headline ?: headText
            if (head != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (q != null) { Badge(q, 22); Spacer(Modifier.width(8.dp)) }
                    else if (headIcon != null) { Icon(headIcon, null, tint = PremiumGold, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
                    Text(head, Modifier.weight(1f), color = if (q != null) accent else RamaDark, fontWeight = FontWeight.Bold, fontSize = 16.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!evalText.isNullOrBlank()) {
                        val white = !evalText.startsWith("-")
                        Text(evalText, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp,
                            color = if (white) Color(0xFF1C1C1E) else Color.White,
                            modifier = Modifier.padding(start = 8.dp).clip(RoundedCornerShape(6.dp))
                                .background(if (white) Color(0xFFF1F1F3) else Color(0xFF3A3A3E)).padding(horizontal = 8.dp, vertical = 2.dp))
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            Box((if (fixedHeight != null) Modifier.weight(1f) else Modifier.heightIn(max = maxBody)).verticalScroll(rememberScrollState())) {
                Text(text, style = MaterialTheme.typography.bodyMedium.copy(color = RamaDark.copy(alpha = 0.92f), fontSize = 14.sp, lineHeight = 20.sp))
            }
            extra?.invoke()
        }
    }
}

// ═══════════════════════════════════════════════════════════════════ finished

@Composable
internal fun FinalPage(report: GameReport, onSummary: () -> Unit, onKeyAgain: () -> Unit, onShare: () -> Unit, onClose: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = RV.page, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(RV.gap)) {
        CoachBubble(null, null, t("That is the whole game. Every mistake you look at now is one you will not make again."), null, highlight = true, maxBody = 120.dp)
        GameRatingCard(report, reviewMySide(report.game.white, report.game.black))
        RCard {
            Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(t("Players"), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, color = RamaDark, fontSize = 15.sp))
                PlayerHead(report.game.white, isWhite = true, isMe = false)
                Spacer(Modifier.width(MID))
                PlayerHead(report.game.black, isWhite = false, isMe = false)
            }
            Row3(t("Accuracy"), { ScoreTile("${report.white.accuracy}", true, true) }, { ResultMid(report) }, { ScoreTile("${report.black.accuracy}", false, true) }, height = 60.dp)
            ResultCaption(report)
            Spacer(Modifier.height(4.dp))
        }
        RCard {
            SectionLabel(t("Key moves"), Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp))
            Row(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 16.dp), verticalAlignment = Alignment.Top) {
                listOf(MoveQuality.BRILLIANT, MoveQuality.GREAT, MoveQuality.MISTAKE, MoveQuality.MISSED_WIN, MoveQuality.BLUNDER).forEach { q ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Badge(q, 28)
                        Spacer(Modifier.height(6.dp))
                        Text("${report.white.counts[q] ?: 0} · ${report.black.counts[q] ?: 0}", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = reviewTone(q))
                        Text(t(q.label), fontSize = 11.sp, color = IosLabelSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Button(onClick = onKeyAgain, enabled = report.keyMoments.isNotEmpty(), colors = ButtonDefaults.buttonColors(containerColor = RamaGreen, contentColor = Color.White),
            shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Icon(Icons.Filled.Replay, null, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp))
            Text(t("Go through the key moments again"), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(RV.gap)) {
            SecondaryButton(Icons.Filled.Share, t("Share"), Modifier.weight(1f), onShare)
            SecondaryButton(Icons.Filled.Analytics, t("Summary"), Modifier.weight(1f), onSummary)
        }
        TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text(t("Close"), color = IosLabelSecondary, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun SecondaryButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(modifier.height(52.dp).clip(shape).background(IosCardRaised).border(1.dp, cardEdge(), shape).clickable(onClick = onClick).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = RamaDark, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp))
        Text(label, color = RamaDark, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ═══════════════════════════════════════════════════════════════════ share

@Composable
internal fun SharePage(report: GameReport) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var bmp by remember(report) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(report) {
        ReviewPlayers.preloadBitmaps(ctx, report.game.white, report.game.black)
        val badges = ReviewShareCard.badges(ctx)
        bmp = withContext(Dispatchers.Default) { runCatching { ReviewShareCard.render(ctx, report, badges) }.getOrNull() }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // the card as big as the page allows, leaving room for the three actions
        val cardW = minOf(maxWidth - RV.page * 2, (maxHeight - 200.dp) * (1080f / 1350f), 420.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = RV.page, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(RV.gap), horizontalAlignment = Alignment.CenterHorizontally) {
            val shape = RoundedCornerShape(18.dp)
            Box(Modifier.width(cardW).aspectRatio(1080f / 1350f).clip(shape).background(Color(0xFF0C3B2C)).border(1.dp, cardEdge(), shape),
                contentAlignment = Alignment.Center) {
                val b = bmp
                if (b == null) CircularProgressIndicator(color = RamaGreen, strokeWidth = 3.dp, modifier = Modifier.size(32.dp))
                else Image(b.asImageBitmap(), t("Review picture"), modifier = Modifier.fillMaxSize())
            }
            Spacer(Modifier.height(4.dp))
            Button(onClick = { bmp?.let { ReviewShareCard.sharePicture(ctx, it, report) } }, enabled = bmp != null, shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RamaGreen, contentColor = Color.White), modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Icon(Icons.Filled.Image, null, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text(t("Share picture"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(RV.gap)) {
                SecondaryButton(Icons.Filled.ContentCopy, t("Copy PGN"), Modifier.weight(1f)) {
                    clipboard.setText(AnnotatedString(ReviewPgn.of(report.game)))
                    if (android.os.Build.VERSION.SDK_INT < 33) android.widget.Toast.makeText(ctx, t("PGN copied"), android.widget.Toast.LENGTH_SHORT).show()
                }
                SecondaryButton(Icons.Filled.Link, t("Share link"), Modifier.weight(1f)) { ReviewShareCard.shareLink(ctx, report) }
            }
            Text(t("The link opens this game on ramachess.com."), style = MaterialTheme.typography.labelMedium.copy(color = IosLabelSecondary))
        }
    }
}

// ═══════════════════════════════════════════════════════════════════ advanced stats

@Composable
internal fun StatsPage(report: GameReport, stats: Pair<List<StatRow>, List<StatRow>>?) {
    if (stats == null) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = RamaGreen) }; return }
    val areas = (stats.first.map { it.area } + stats.second.map { it.area }).distinct()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = RV.page, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(RV.gap)) {
        areas.forEach { area ->
            RCard {
                Text(t(area.label), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = RamaDark, fontSize = 17.sp),
                    modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp))
                val sides = listOf(Triple(report.game.white, stats.first, true), Triple(report.game.black, stats.second, false))
                sides.forEachIndexed { si, (name, rows, isWhite) ->
                    val row = rows.firstOrNull { it.area == area } ?: return@forEachIndexed
                    if (si == 1) HairLine()
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PlayerAvatar(name, isWhite, false, 28.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = RamaDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            row.grade?.let { g ->
                                val tone = reviewTone(g)
                                Row(Modifier.clip(RoundedCornerShape(50)).background(tone.copy(alpha = 0.14f)).padding(start = 4.dp, end = 10.dp, top = 3.dp, bottom = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Badge(g, 20); Spacer(Modifier.width(6.dp))
                                    Text(t(g.label), color = tone, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        row.reasons.forEach { r ->
                            Row(Modifier.padding(start = 38.dp, top = 2.dp)) {
                                Box(Modifier.padding(top = 8.dp).size(4.dp).clip(CircleShape).background(IosLabelSecondary))
                                Spacer(Modifier.width(8.dp))
                                Text(r, style = MaterialTheme.typography.bodySmall.copy(color = IosLabelSecondary, fontSize = 13.sp, lineHeight = 19.sp))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
        Text(t("Grades come from this game's move grades per phase: Opening = book moves, development and slips; Tactics = tactics missed or allowed; Strategy = the quiet moves; Endgame = the moves after the pieces came off."),
            style = MaterialTheme.typography.labelSmall.copy(color = IosLabelSecondary, lineHeight = 16.sp), modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
    }
}
