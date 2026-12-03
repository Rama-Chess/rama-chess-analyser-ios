package com.ramachess.app.ui.review

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.Insights
import com.ramachess.app.engine.MoveQuality
import com.ramachess.app.ui.components.chatHeaderInsets
import com.ramachess.app.ui.components.dialogBottomInsets
import com.ramachess.app.ui.theme.*

/*
 * Game Review design tokens (nov03 UI polish, "review pages should look professional"): one card, one
 * section label, one pill and one colour per grade for every review page, so the pages read as one product.
 * Spacing is on an 8 dp grid: page padding 16, card padding 16, gaps 12.
 */

internal object RV {
    val page = 16.dp
    val gap = 12.dp
    val cardRadius = 16.dp
    val rowH = 36.dp
}

/**
 * Grade text colour that reads on the page it sits on, from the Rama move-feedback icons (GradeBadge.kt,
 * tools/grade-icons/build.py): on the dark page the icon's light top tone, on the light page its deeper body
 * tone, so "Best 17" matches its badge and never sinks into the card.
 */
fun reviewColor(q: MoveQuality, dark: Boolean): Color = if (dark) when (q) {
    MoveQuality.BRILLIANT -> Color(0xFFB08CFF)   // prism Brilliant (owner nov03): light violet on dark
    MoveQuality.GREAT -> Color(0xFF7AA5FF)
    MoveQuality.BEST -> Color(0xFF34D399)
    MoveQuality.EXCELLENT -> Color(0xFF7FD36F)
    MoveQuality.GOOD -> Color(0xFFA9D3A3)
    MoveQuality.BOOK -> Color(0xFFD3A57A)
    MoveQuality.INACCURACY -> Color(0xFFFFC548)
    MoveQuality.MISTAKE -> Color(0xFFFF9A55)
    MoveQuality.MISSED_WIN -> Color(0xFFFF8C8A)
    MoveQuality.BLUNDER -> Color(0xFFFF6B6B)
} else when (q) {
    MoveQuality.BRILLIANT -> Color(0xFF7A45F0)   // prism Brilliant: deep violet on light
    MoveQuality.GREAT -> Color(0xFF2556D3)
    MoveQuality.BEST -> Color(0xFF0B8A5C)
    MoveQuality.EXCELLENT -> Color(0xFF3A963A)
    MoveQuality.GOOD -> Color(0xFF5E8F5A)
    MoveQuality.BOOK -> Color(0xFF8F6038)
    MoveQuality.INACCURACY -> Color(0xFFC98600)
    MoveQuality.MISTAKE -> Color(0xFFD85E12)
    MoveQuality.MISSED_WIN -> Color(0xFFD9434F)
    MoveQuality.BLUNDER -> Color(0xFFC81E2C)
}

@Composable
fun reviewTone(q: MoveQuality): Color = reviewColor(q, LocalDarkTheme.current)

/** A hairline that shows the card edge on the dark page (where card and page are both near-black). */
@Composable
internal fun cardEdge(): Color = if (LocalDarkTheme.current) Color(0x14FFFFFF) else Color(0x0F000000)

@Composable
internal fun RCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(RV.cardRadius)
    Column(modifier.fillMaxWidth().clip(shape).background(IosCard).border(1.dp, cardEdge(), shape), content = content)
}

/** Small caps label above a block ("MOVES", "ADVANCED STATS"). */
@Composable
internal fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), modifier, color = IosLabelSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.9.sp)
}

@Composable
internal fun HairLine(inset: Dp = 16.dp) {
    Box(Modifier.fillMaxWidth().padding(horizontal = inset).height(1.dp).background(IosSeparator.copy(alpha = 0.7f)))
}

/** The score tile (accuracy / game rating): light tile for White, dark tile for Black, like the pieces. */
@Composable
internal fun ScoreTile(v: String, white: Boolean, big: Boolean, modifier: Modifier = Modifier) {
    val dark = LocalDarkTheme.current
    val bg = if (white) Color(0xFFF7F7F8) else if (dark) Color(0xFF3A3A3E) else Color(0xFF2B2B2F)
    val shape = RoundedCornerShape(10.dp)
    Box(modifier.widthIn(min = if (big) 72.dp else 64.dp).height(if (big) 44.dp else 34.dp).clip(shape).background(bg)
        .border(1.dp, if (white) Color(0x1F000000) else Color(0x1FFFFFFF), shape), contentAlignment = Alignment.Center) {
        Text(v, color = if (white) Color(0xFF1C1C1E) else Color.White, fontWeight = FontWeight.ExtraBold,
            fontSize = if (big) 22.sp else 16.sp, modifier = Modifier.padding(horizontal = 10.dp))
    }
}

/**
 * Test hook: fixed system-bar insets (status top / navigation bottom) so the screenshot tests can see what sits under
 * a 48 dp gesture bar. Null on the phone, where [reviewSystemBars] measures the real window.
 */
internal val LocalReviewInsets = androidx.compose.runtime.staticCompositionLocalOf<PaddingValues?> { null }

/**
 * Keeps a review page between the phone's status bar and its navigation bar (owner nov03, twice: "still cropped
 * while reviewing").
 *
 * Why the old reviewNavBarPadding() (raw WindowInsets.navigationBars) did nothing: the review pages live in a Compose
 * Dialog, and from API 31 a Dialog window is "floating" and gets NO insets dispatched (see SystemInsets.kt) - inside
 * it every WindowInsets reads 0, raw or not. On the Motorola the full-screen dialog window is as tall as the display,
 * so the last ~48 dp (buttons, the footer, the controls) sat under the gesture bar.
 *
 * Now: the status / navigation bar heights come from the Activity's window ([SystemInsets], measured by
 * SystemInsetsProbe), and the page measures where its window really starts and ends on screen and pads only the
 * part that overlaps a bar ([chatHeaderInsets] / [dialogBottomInsets]) - right on edge-to-edge windows and on phones
 * that already place the dialog between the bars.
 */
@Composable
internal fun Modifier.reviewSystemBars(): Modifier {
    LocalReviewInsets.current?.let { return this.padding(it) }
    return this.chatHeaderInsets().dialogBottomInsets()
}

/**
 * "Do you want to go back? It will remove your analysis." (owner nov03) - asked on the phone's Back and on the top
 * bar's back / close in every review phase. Yes = leave and drop the review, No = stay.
 */
@Composable
internal fun ReviewLeaveDialog(onYes: () -> Unit, onNo: () -> Unit) {
    com.ramachess.app.ui.components.RamaConfirmDialog(
        title = com.ramachess.app.i18n.t("Do you want to go back?"),
        message = com.ramachess.app.i18n.t("It will remove your analysis."),
        confirmLabel = com.ramachess.app.i18n.t("Yes"),
        cancelLabel = com.ramachess.app.i18n.t("No"),
        onConfirm = onYes, onDismiss = onNo,
        icon = androidx.compose.material.icons.Icons.Filled.Insights, destructive = true,
    )
}
