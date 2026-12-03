package com.ramachess.app.ui.review

import com.ramachess.app.ui.components.drawText

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ramachess.app.engine.review.Skill
import com.ramachess.app.engine.review.SkillTab
import com.ramachess.app.engine.review.Skills
import com.ramachess.app.i18n.t
import com.ramachess.app.ui.theme.*
import jcompat.lang.Math

/*
 * The Skills page of the Game Review (owner nov03): five tabs, every skill with its own small icon,
 * "x / N", a progress bar and "Mastered" when full. The icons are drawn here (a piece figure + a mark),
 * our own art in our own colours.
 */

private enum class Mark { NONE, ARROW_UP, ARROW_BACK, FORK, PIN, X, CHECK, SHIELD, STAR, CROWN, TARGET, LINK, PLUS, TWO, BOLT, EQUAL, BLOCK, LOCK, FLAG, WAVE, NUM }

private class IconSpec(val glyph: String, val mark: Mark, val num: String = "")

private val ICONS: Map<String, IconSpec> = mapOf(
    "captures" to IconSpec("♞", Mark.X), "checks" to IconSpec("♛", Mark.PLUS), "castles" to IconSpec("♜", Mark.SHIELD),
    "checkmates" to IconSpec("♚", Mark.CROWN), "free_pieces" to IconSpec("♝", Mark.STAR), "defends" to IconSpec("♟", Mark.SHIELD),
    "retreats" to IconSpec("♞", Mark.ARROW_BACK),
    "develops" to IconSpec("♞", Mark.ARROW_UP), "pawns_center" to IconSpec("♟", Mark.TARGET), "strikes_center" to IconSpec("♟", Mark.BOLT),
    "connects_rooks" to IconSpec("♜", Mark.LINK), "completes_development" to IconSpec("♝", Mark.CHECK),
    "book1" to IconSpec("", Mark.NUM, "1"), "book2" to IconSpec("", Mark.NUM, "2"), "book3" to IconSpec("", Mark.NUM, "3"), "book4" to IconSpec("", Mark.NUM, "4"),
    "fianchetto" to IconSpec("♝", Mark.WAVE),
    "recaptures" to IconSpec("♟", Mark.ARROW_BACK), "winning_captures" to IconSpec("♛", Mark.X), "blocks" to IconSpec("♝", Mark.BLOCK),
    "forks" to IconSpec("♟", Mark.FORK), "pins" to IconSpec("♝", Mark.PIN), "defends_mate" to IconSpec("♚", Mark.SHIELD),
    "absolute_pins" to IconSpec("♚", Mark.PIN), "discovered_attacks" to IconSpec("♜", Mark.BOLT), "knight_forks" to IconSpec("♞", Mark.FORK),
    "skewers" to IconSpec("♜", Mark.PIN), "attacks_pinned" to IconSpec("♟", Mark.TARGET), "traps" to IconSpec("♞", Mark.LOCK),
    "removes_defender" to IconSpec("♝", Mark.X), "royal_forks" to IconSpec("♚", Mark.FORK), "discovered_checks" to IconSpec("♚", Mark.BOLT),
    "counter_threats" to IconSpec("♛", Mark.ARROW_BACK), "defends_tactics" to IconSpec("♞", Mark.SHIELD), "exploits_pins" to IconSpec("♜", Mark.STAR),
    "double_checks" to IconSpec("♚", Mark.TWO), "brilliant_sacs" to IconSpec("♝", Mark.STAR), "queen_sacs" to IconSpec("♛", Mark.STAR),
    "equal_trades" to IconSpec("♞", Mark.EQUAL), "powerful_bishops" to IconSpec("♝", Mark.TWO), "rook_open_file" to IconSpec("♜", Mark.ARROW_UP),
    "kicks" to IconSpec("♟", Mark.ARROW_UP), "outposts" to IconSpec("♞", Mark.FLAG), "simplifies" to IconSpec("♛", Mark.EQUAL),
    "doubles_rooks" to IconSpec("♜", Mark.TWO), "batteries" to IconSpec("♛", Mark.BOLT), "prevents_castling" to IconSpec("♚", Mark.LOCK),
    "wins_tempo" to IconSpec("♞", Mark.BOLT), "avoids_trades" to IconSpec("♝", Mark.ARROW_BACK), "develops_tempo" to IconSpec("♝", Mark.ARROW_UP),
    "damages_pawns" to IconSpec("♟", Mark.X), "en_passant" to IconSpec("♟", Mark.WAVE), "improves_pawns" to IconSpec("♟", Mark.CHECK),
    "pawn_storms" to IconSpec("♟", Mark.WAVE),
    "promotions" to IconSpec("♛", Mark.ARROW_UP), "ladder_mates" to IconSpec("♜", Mark.TWO), "backrank_mates" to IconSpec("♜", Mark.CROWN),
    "pushes_passer" to IconSpec("♟", Mark.ARROW_UP), "queen_mates" to IconSpec("♛", Mark.CROWN), "rook_mates" to IconSpec("♜", Mark.CROWN),
    "makes_passer" to IconSpec("♟", Mark.STAR), "activates_king" to IconSpec("♚", Mark.ARROW_UP), "rook_seventh" to IconSpec("", Mark.NUM, "7"),
    "rook_supports_passer" to IconSpec("♜", Mark.SHIELD), "opposition" to IconSpec("♚", Mark.EQUAL), "rooks_seventh_connected" to IconSpec("♜", Mark.LINK),
    "rook_blocks_passer" to IconSpec("♜", Mark.BLOCK), "protected_passer" to IconSpec("♟", Mark.LINK), "kp_endgame" to IconSpec("♚", Mark.NONE),
    "queen_endgame" to IconSpec("♛", Mark.NONE), "rook_endgame" to IconSpec("♜", Mark.NONE), "minor_endgame" to IconSpec("♞", Mark.NONE),
)

fun tabColor(tab: SkillTab): Color = when (tab) {
    SkillTab.FUNDAMENTALS -> Color(0xFF00A86B)
    SkillTab.OPENINGS -> Color(0xFF2F80ED)
    SkillTab.TACTICS -> Color(0xFFE0A100)
    SkillTab.STRATEGY -> Color(0xFF8E44AD)
    SkillTab.ENDGAMES -> Color(0xFFD9534F)
}

/** Our own skill icon: a rounded tile in the tab's colour, a piece figure and a small mark. */
@Composable
fun SkillIcon(skill: Skill, active: Boolean, modifier: Modifier = Modifier.size(44.dp)) {
    val spec = ICONS[skill.id] ?: IconSpec("♟", Mark.NONE)
    val base = tabColor(skill.tab)
    val tile = if (active) base else Color(0xFF9AA0A6)
    Canvas(modifier) {
        val w = size.width; val h = size.height
        drawRoundRect(tile.copy(alpha = 0.18f), cornerRadius = CornerRadius(w * 0.22f))
        drawRoundRect(tile, style = Stroke(w * 0.04f), cornerRadius = CornerRadius(w * 0.22f))
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(255, (tile.red * 255).toInt(), (tile.green * 255).toInt(), (tile.blue * 255).toInt())
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        if (spec.mark == Mark.NUM) {
            paint.textSize = h * 0.5f
            drawContext.canvas.nativeCanvas.drawText(spec.num, w * 0.5f, h * 0.68f, paint)
            // a little book page behind the number (book moves) / a rank line (7th rank)
            drawLine(tile, Offset(w * 0.22f, h * 0.82f), Offset(w * 0.78f, h * 0.82f), w * 0.05f, StrokeCap.Round)
            return@Canvas
        }
        paint.textSize = h * 0.62f
        drawContext.canvas.nativeCanvas.drawText(spec.glyph, w * 0.42f, h * 0.70f, paint)
        drawMark(spec.mark, tile, w, h)
    }
}

private fun DrawScope.drawMark(mark: Mark, c: Color, w: Float, h: Float) {
    val cx = w * 0.76f; val cy = h * 0.27f; val r = w * 0.16f
    val sw = w * 0.055f
    if (mark == Mark.NONE) return
    drawCircle(Color.White, r * 1.15f, Offset(cx, cy))
    drawCircle(c, r * 1.15f, Offset(cx, cy), style = Stroke(w * 0.03f))
    fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(c, Offset(cx + x1 * r, cy + y1 * r), Offset(cx + x2 * r, cy + y2 * r), sw, StrokeCap.Round)
    when (mark) {
        Mark.ARROW_UP -> { line(0f, 0.7f, 0f, -0.7f); line(0f, -0.7f, -0.5f, -0.2f); line(0f, -0.7f, 0.5f, -0.2f) }
        Mark.ARROW_BACK -> { line(0.7f, 0f, -0.7f, 0f); line(-0.7f, 0f, -0.2f, -0.5f); line(-0.7f, 0f, -0.2f, 0.5f) }
        Mark.FORK -> { line(0f, 0.7f, 0f, 0f); line(0f, 0f, -0.6f, -0.6f); line(0f, 0f, 0.6f, -0.6f) }
        Mark.PIN -> { line(-0.7f, 0.7f, 0.7f, -0.7f); drawCircle(c, r * 0.28f, Offset(cx, cy)) }
        Mark.X -> { line(-0.55f, -0.55f, 0.55f, 0.55f); line(-0.55f, 0.55f, 0.55f, -0.55f) }
        Mark.CHECK -> { line(-0.6f, 0f, -0.15f, 0.5f); line(-0.15f, 0.5f, 0.65f, -0.5f) }
        Mark.SHIELD -> {
            val p = Path().apply {
                moveTo(cx, cy - r * 0.75f); lineTo(cx + r * 0.6f, cy - r * 0.45f); lineTo(cx + r * 0.45f, cy + r * 0.35f)
                lineTo(cx, cy + r * 0.75f); lineTo(cx - r * 0.45f, cy + r * 0.35f); lineTo(cx - r * 0.6f, cy - r * 0.45f); close()
            }
            drawPath(p, c)
        }
        Mark.STAR -> {
            val p = Path()
            for (i in 0 until 10) {
                val a = Math.PI / 2 + i * Math.PI / 5
                val rr = if (i % 2 == 0) r * 0.8f else r * 0.35f
                val x = cx + (Math.cos(a) * rr).toFloat(); val y = cy - (Math.sin(a) * rr).toFloat()
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close(); drawPath(p, c)
        }
        Mark.CROWN -> {
            val p = Path().apply {
                moveTo(cx - r * 0.7f, cy + r * 0.5f); lineTo(cx - r * 0.7f, cy - r * 0.4f); lineTo(cx - r * 0.3f, cy)
                lineTo(cx, cy - r * 0.6f); lineTo(cx + r * 0.3f, cy); lineTo(cx + r * 0.7f, cy - r * 0.4f); lineTo(cx + r * 0.7f, cy + r * 0.5f); close()
            }
            drawPath(p, c)
        }
        Mark.TARGET -> { drawCircle(c, r * 0.65f, Offset(cx, cy), style = Stroke(sw)); drawCircle(c, r * 0.22f, Offset(cx, cy)) }
        Mark.LINK -> {
            drawRoundRect(c, Offset(cx - r * 0.8f, cy - r * 0.3f), Size(r * 0.9f, r * 0.6f), CornerRadius(r * 0.3f), style = Stroke(sw))
            drawRoundRect(c, Offset(cx - r * 0.1f, cy - r * 0.3f), Size(r * 0.9f, r * 0.6f), CornerRadius(r * 0.3f), style = Stroke(sw))
        }
        Mark.PLUS -> { line(0f, -0.6f, 0f, 0.6f); line(-0.6f, 0f, 0.6f, 0f) }
        Mark.TWO -> { drawCircle(c, r * 0.3f, Offset(cx - r * 0.35f, cy)); drawCircle(c, r * 0.3f, Offset(cx + r * 0.35f, cy)) }
        Mark.BOLT -> {
            val p = Path().apply {
                moveTo(cx + r * 0.2f, cy - r * 0.8f); lineTo(cx - r * 0.45f, cy + r * 0.1f); lineTo(cx, cy + r * 0.1f)
                lineTo(cx - r * 0.2f, cy + r * 0.8f); lineTo(cx + r * 0.45f, cy - r * 0.1f); lineTo(cx, cy - r * 0.1f); close()
            }
            drawPath(p, c)
        }
        Mark.EQUAL -> { line(-0.55f, -0.25f, 0.55f, -0.25f); line(-0.55f, 0.25f, 0.55f, 0.25f) }
        Mark.BLOCK -> drawRect(c, Offset(cx - r * 0.55f, cy - r * 0.2f), Size(r * 1.1f, r * 0.4f))
        Mark.LOCK -> {
            drawRect(c, Offset(cx - r * 0.5f, cy - r * 0.05f), Size(r * 1.0f, r * 0.7f))
            drawArc(c, 180f, 180f, false, Offset(cx - r * 0.33f, cy - r * 0.6f), Size(r * 0.66f, r * 0.9f), style = Stroke(sw))
        }
        Mark.FLAG -> { line(-0.4f, 0.7f, -0.4f, -0.7f); drawRect(c, Offset(cx - r * 0.4f, cy - r * 0.7f), Size(r * 0.95f, r * 0.6f)) }
        Mark.WAVE -> { line(-0.7f, 0.3f, -0.25f, -0.3f); line(-0.25f, -0.3f, 0.2f, 0.3f); line(0.2f, 0.3f, 0.7f, -0.3f) }
        else -> {}
    }
}

@Composable
fun SkillsPage(progress: Map<String, Int>, gainedThisGame: Map<String, Int>, pointsThisGame: Int?) {
    var tab by remember { mutableStateOf(SkillTab.FUNDAMENTALS) }
    val dark = LocalDarkTheme.current
    Column(Modifier.fillMaxSize()) {
        // overview: mastered ring + this game's points
        val mastered = Skills.ALL.count { (progress[it.id] ?: 0) >= it.max }
        val total = Skills.ALL.size
        val shape = RoundedCornerShape(16.dp)
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(shape).background(IosCard)
            .border(1.dp, cardEdge(), shape).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                val frac = mastered.toFloat() / total.coerceAtLeast(1)
                Canvas(Modifier.fillMaxSize()) {
                    val sw = 6.dp.toPx()
                    drawArc(Color(0x26888888), 0f, 360f, false, Offset(sw / 2, sw / 2), Size(size.width - sw, size.height - sw), style = Stroke(sw))
                    drawArc(PremiumGold, -90f, 360f * frac, false, Offset(sw / 2, sw / 2), Size(size.width - sw, size.height - sw), style = Stroke(sw, cap = StrokeCap.Round))
                }
                Text("${(mastered * 100) / total.coerceAtLeast(1)}%", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = RamaDark)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(t("{0} of {1} mastered", mastered, total), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = RamaDark)
                Text(t("Every reviewed game adds to your skills."), fontSize = 13.sp, color = IosLabelSecondary, lineHeight = 18.sp)
            }
            if (pointsThisGame != null && pointsThisGame > 0) {
                Spacer(Modifier.width(8.dp))
                Column(Modifier.clip(RoundedCornerShape(12.dp)).background(RamaGreenTint).padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("+$pointsThisGame", color = RamaGreenAccent, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                    Text(t("this game"), color = RamaGreenAccent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        ScrollableTabRow(selectedTabIndex = tab.ordinal, edgePadding = 16.dp, containerColor = Color.Transparent,
            contentColor = RamaDark, divider = { Box(Modifier.fillMaxWidth().height(1.dp).background(IosSeparator.copy(alpha = 0.6f))) },
            indicator = { pos ->
                TabRowDefaults.Indicator(Modifier.tabIndicatorOffset(pos[tab.ordinal]).padding(horizontal = 12.dp).clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)),
                    height = 3.dp, color = tabColor(tab))
            }) {
            SkillTab.values().forEach { tb ->
                val inTab = Skills.of(tb)
                val doneIn = inTab.count { (progress[it.id] ?: 0) >= it.max }
                Tab(selected = tab == tb, onClick = { tab = tb }, text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(t(tb.label), fontWeight = if (tab == tb) FontWeight.Bold else FontWeight.Medium, fontSize = 14.sp,
                            color = if (tab == tb) RamaDark else IosLabelSecondary)
                        Spacer(Modifier.width(6.dp))
                        Text("$doneIn/${inTab.size}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                            color = if (tab == tb) tabColor(tb) else IosLabelSecondary.copy(alpha = 0.7f))
                    }
                })
            }
        }
        val list = Skills.of(tab).sortedByDescending { (gainedThisGame[it.id] ?: 0) > 0 }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list, key = { it.id }) { sk -> SkillRow(sk, progress[sk.id] ?: 0, gainedThisGame[sk.id] ?: 0) }
        }
    }
}

@Composable
private fun SkillRow(sk: Skill, have: Int, gained: Int) {
    val done = have >= sk.max
    val col = tabColor(sk.tab)
    val shape = RoundedCornerShape(14.dp)
    Row(Modifier.fillMaxWidth().clip(shape).background(IosCard)
        .border(1.dp, if (done) col.copy(alpha = 0.45f) else cardEdge(), shape).padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        SkillIcon(sk, active = have > 0)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t(sk.label), Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = if (have > 0) RamaDark else IosLabelSecondary)
                if (gained > 0) Text("+$gained", color = RamaGreenAccent, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                    modifier = Modifier.padding(end = 8.dp).clip(RoundedCornerShape(50)).background(RamaGreenTint).padding(horizontal = 8.dp, vertical = 1.dp))
                if (done) Row(Modifier.clip(RoundedCornerShape(50)).background(col.copy(alpha = 0.16f)).padding(start = 6.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.CheckCircle, null, tint = col, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(4.dp))
                    Text(t("Mastered"), fontWeight = FontWeight.Bold, fontSize = 12.sp, color = col)
                } else Text("${minOf(have, sk.max)} / ${sk.max}", fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                    color = if (have > 0) RamaDark else IosLabelSecondary)
            }
            Spacer(Modifier.height(8.dp))
            val frac = (have.toFloat() / sk.max).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(IosFill)) {
                if (frac > 0f) Box(Modifier.fillMaxWidth(frac).fillMaxHeight().clip(RoundedCornerShape(50)).background(col))
            }
        }
    }
}
