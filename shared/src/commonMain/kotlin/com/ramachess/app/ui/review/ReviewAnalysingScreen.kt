package com.ramachess.app.ui.review

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ramachess.app.R
import com.ramachess.app.engine.ChessGame
import com.ramachess.app.engine.Square
import com.ramachess.app.i18n.t
import com.ramachess.app.ui.components.ChessBoardAuto
import com.ramachess.app.ui.theme.*
import jcompat.lang.System
import jcompat.lang.Math

/*
 * Game Review page 1 (owner nov03: "Clicking Game Review: it becomes a NEW PAGE with the moves' analysing
 * progress and a beautiful animation"). The board plays the game move by move as the engine reaches each
 * position, a progress ring counts "Analysing move 23 / 61", the Rama coach waits beside it with a chess
 * fact. Run in background / Stop as before. When the analysis is done the same page turns into the results.
 */

private val FACTS = listOf(
    "The longest possible chess game is over 5,900 moves.",
    "The word checkmate comes from the Persian \"shah mat\" - the king is helpless.",
    "There are more possible chess games than atoms in the observable universe.",
    "The knight is the only piece that can jump over others.",
    "Castling was added to chess in the Middle Ages to make the king safe faster.",
    "The first computer to beat a world champion in a match was Deep Blue, in 1997.",
    "A pawn that reaches the last rank can become any piece - even a second queen.",
    "En passant is the only capture where the piece does not land on the captured piece's square.",
)

@Composable
fun ReviewAnalysingDialog(
    fens: List<String>,
    ucis: List<String>,
    progress: Float,
    reviewsLeft: Int?,
    onBackground: () -> Unit,
    onStop: () -> Unit,
) {
    // Back asks first (owner nov03): "Do you want to go back? It will remove your analysis." Yes = stop and drop it.
    var leave by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = { leave = true }, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false, dismissOnBackPress = false)) {
        Surface(Modifier.fillMaxSize(), color = IosGroupedBg) {
            androidx.activity.compose.BackHandler { leave = true }
            ReviewAnalysingPage(fens, ucis, progress, reviewsLeft, onBackground, onStop)
        }
        if (leave) ReviewLeaveDialog(onYes = { leave = false; onStop() }, onNo = { leave = false })
    }
}

@Composable
fun ReviewAnalysingPage(fens: List<String>, ucis: List<String>, progress: Float, reviewsLeft: Int?, onBackground: () -> Unit, onStop: () -> Unit) {
    val total = (fens.size - 1).coerceAtLeast(1)
    val done = (progress.coerceIn(0f, 1f) * fens.size).toInt().coerceIn(0, total)
    // the board follows the engine one move behind, sliding each move in
    val shown = (done - 1).coerceIn(0, total)
    val game = remember(shown) { ChessGame().apply { loadFen(fens.getOrElse(shown) { fens.first() }) } }
    val last = ucis.getOrNull(shown - 1)?.let { u -> Square.fromAlgebraic(u.take(2))?.let { f -> Square.fromAlgebraic(u.drop(2).take(2))?.let { f to it } } }
    var trig by remember { mutableIntStateOf(0) }
    LaunchedEffect(shown) { trig++ }
    val pulse = rememberInfiniteTransition(label = "pulse")
    val scale by pulse.animateFloat(0.96f, 1.04f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "s")
    val spin by pulse.animateFloat(0f, 360f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "r")
    var fact by remember { mutableIntStateOf((System.currentTimeMillis() / 1000 % FACTS.size).toInt()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(6000); fact = (fact + 1) % FACTS.size } }
    val anim by animateFloatAsState(progress.coerceIn(0f, 1f), tween(500), label = "p")

    val dark = LocalDarkTheme.current
    Column(Modifier.fillMaxSize().reviewSystemBars().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        // header, same height and type as the review pages
        Row(Modifier.fillMaxWidth().height(56.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).background(RamaGreen), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Insights, null, tint = Color.White, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text(t("Game Review"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = RamaDark, fontSize = 18.sp))
        }
        // the board sits under the header; the card follows it and the buttons stay at the bottom
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopCenter) {
            val side = minOf(maxWidth, maxHeight - 260.dp, 440.dp).coerceAtLeast(160.dp)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(8.dp))
            Box(Modifier.size(side).clip(RoundedCornerShape(12.dp))) {
                ChessBoardAuto(game = game, flipped = false, selectedSquare = null, legalMoves = emptyList(), lastMove = last,
                    arrows = emptyList(), highlights = emptyMap(), badges = emptyMap(), animTrigger = trig, animMove = last,
                    onDragMove = { _, _ -> }, onSquareClick = { }, modifier = Modifier.size(side))
            }
            Spacer(Modifier.height(16.dp))
            // progress card: coach in a ring, the count, a calm bar, a chess fact
            val cardShape = RoundedCornerShape(16.dp)
            Column(Modifier.fillMaxWidth().clip(cardShape).background(IosCard)
                .border(1.dp, if (dark) Color(0x14FFFFFF) else Color(0x0F000000), cardShape).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxSize()) {
                            val sw = 5.dp.toPx()
                            drawArc(Color(0x26888888), 0f, 360f, false, Offset(sw / 2, sw / 2), Size(size.width - sw, size.height - sw), style = Stroke(sw))
                            drawArc(RamaGreen, -90f, 360f * anim, false, Offset(sw / 2, sw / 2), Size(size.width - sw, size.height - sw), style = Stroke(sw, cap = StrokeCap.Round))
                            val a = Math.toRadians((spin - 90).toDouble())
                            val rr = (size.width - sw) / 2
                            drawCircle(RamaGreen.copy(alpha = 0.35f), sw * 0.7f, Offset(center.x + (Math.cos(a) * rr).toFloat(), center.y + (Math.sin(a) * rr).toFloat()))
                        }
                        Image(painterResource(R.drawable.puzzle_coach), t("Rama coach"), contentScale = ContentScale.Crop,
                            modifier = Modifier.size(46.dp).scale(scale).clip(CircleShape).background(RamaGreen))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t("Analysing your game"), fontWeight = FontWeight.Bold, fontSize = 17.sp, color = RamaDark)
                        Spacer(Modifier.height(2.dp))
                        Text(t("Move {0} of {1}", done.coerceAtLeast(1), total), fontSize = 13.sp, color = IosLabelSecondary, fontWeight = FontWeight.Medium)
                    }
                    Text("${(anim * 100).toInt()}%", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = RamaGreenAccent)
                }
                Spacer(Modifier.height(14.dp))
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(IosFill)) {
                    Box(Modifier.fillMaxWidth(anim.coerceAtLeast(0.02f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(RamaGreen))
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(IosFill.copy(alpha = 0.5f)).padding(12.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Filled.Lightbulb, null, tint = PremiumGold, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(t("Did you know?"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = IosLabelSecondary)
                        Text(t(FACTS[fact]), style = MaterialTheme.typography.bodySmall.copy(color = RamaDark, fontSize = 13.sp, lineHeight = 18.sp))
                    }
                }
            }
            }
        }
        if (reviewsLeft != null) {
            Spacer(Modifier.height(10.dp))
            Text(t("Reviews left today: {0}", reviewsLeft), style = MaterialTheme.typography.labelMedium.copy(color = IosLabelSecondary))
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).height(IntrinsicSize.Min)) {
            OutlinedButton(onClick = onStop, shape = RoundedCornerShape(14.dp), border = androidx.compose.foundation.BorderStroke(1.dp, IosSeparator),
                modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 52.dp)) {
                Text(t("Stop"), color = RamaRed, fontWeight = FontWeight.SemiBold)
            }
            Button(onClick = onBackground, shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = RamaGreen, contentColor = Color.White),
                modifier = Modifier.weight(1.6f).fillMaxHeight().heightIn(min = 52.dp)) { Text(t("Run in background"), fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
        }
    }
}

/**
 * The server said no review is left today: the Store sells one (owner nov06: no price here, it is set in the Store), or upgrade.
 */
@Composable
fun NoReviewsLeftSheet(coins: Int?, onStore: () -> Unit, onUpgrade: () -> Unit, onDismiss: () -> Unit) {
    com.ramachess.app.ui.components.RamaDialog(title = t("No reviews left today"), icon = Icons.Filled.Analytics, onDismiss = onDismiss) {
        Text(t("Your plan's Game Reviews for today are used up. Buy one more in the Store, or upgrade for more reviews every day."),
            style = MaterialTheme.typography.bodyMedium.copy(color = RamaDark, lineHeight = 20.sp), textAlign = TextAlign.Center)
        if (coins != null) {
            Spacer(Modifier.height(6.dp))
            Text(t("You have {0} coins", coins), style = MaterialTheme.typography.labelMedium.copy(color = IosLabelSecondary),
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(14.dp))
        Button(onClick = onStore, shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE0A100), contentColor = Color(0xFF2A1E00)),
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
            Icon(Icons.Filled.MonetizationOn, null); Spacer(Modifier.width(8.dp)); Text(t("Go to Store to Buy Review"), fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        Button(onClick = onUpgrade, shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = RamaGreen, contentColor = Color.White),
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Icon(Icons.Filled.WorkspacePremium, null); Spacer(Modifier.width(8.dp)); Text(t("Upgrade"), fontWeight = FontWeight.Bold) }
        TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text(t("Not now"), color = IosLabelSecondary) }
    }
}
