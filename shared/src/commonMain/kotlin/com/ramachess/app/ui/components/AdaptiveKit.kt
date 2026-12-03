package com.ramachess.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The landscape kit (owner, oct02: "in landscape the content should use all of it - middle, left, right grid").
 *
 * Sideways a phone is short and very wide, and a single centred column wastes two thirds of it. These three
 * helpers are the whole vocabulary: ask [isLandscape], lay cards out with [AdaptiveGrid], and split a page
 * into side-by-side panes with [AdaptivePanes]. In portrait every one of them is the plain single column the
 * page already had, so a screen can adopt them without its portrait look changing.
 */

/** True when the window is wider than it is tall. */
@Composable
fun isLandscape(): Boolean {
    val cfg = LocalConfiguration.current
    return cfg.screenWidthDp > cfg.screenHeightDp
}

/** How many columns of cards fit: one per [minCell] of width, at least 1 and at most [max]. */
@Composable
fun adaptiveColumns(minCell: Dp = 300.dp, max: Int = 3): Int =
    (LocalConfiguration.current.screenWidthDp / minCell.value).toInt().coerceIn(1, max)

/**
 * Children in rows of [columns] equal cells. Not lazy - for the short runs of cards inside a scrolling page
 * (a long list wants LazyVerticalGrid). A row is as tall as its tallest cell.
 */
@Composable
fun AdaptiveGrid(
    columns: Int,
    modifier: Modifier = Modifier,
    hSpacing: Dp = 12.dp,
    vSpacing: Dp = 12.dp,
    content: @Composable () -> Unit,
) {
    Layout(content, modifier) { measurables, constraints ->
        val cols = columns.coerceAtLeast(1)
        val gapX = hSpacing.roundToPx()
        val gapY = vSpacing.roundToPx()
        // Inside a horizontally scrolling parent the width is unbounded; fall back to 320dp cells there
        // rather than dividing "infinity" (which would overflow the Constraints and crash).
        val totalW = if (constraints.hasBoundedWidth) constraints.maxWidth
            else (320.dp.roundToPx() * cols + gapX * (cols - 1)).coerceAtLeast(constraints.minWidth)
        val cellW = ((totalW - gapX * (cols - 1)) / cols).coerceAtLeast(0)
        val cell = Constraints(minWidth = cellW, maxWidth = cellW)
        val placeables = measurables.map { it.measure(cell) }
        val rowHeights = placeables.chunked(cols).map { row -> row.maxOf { it.height } }
        val height = rowHeights.sum() + gapY * (rowHeights.size - 1).coerceAtLeast(0)
        layout(totalW, height.coerceIn(constraints.minHeight, constraints.maxHeight)) {
            var y = 0
            placeables.chunked(cols).forEachIndexed { r, row ->
                row.forEachIndexed { c, p -> p.placeRelative(c * (cellW + gapX), y) }
                y += rowHeights[r] + gapY
            }
        }
    }
}

/**
 * A page in up to three panes. Sideways they stand next to each other - left, middle, right - each scrolling
 * on its own; upright they stack in ONE scrolling column in the order middle, left, right (the middle pane is
 * the page's main content). A pane left null is skipped, so two panes work the same way.
 */
@Composable
fun AdaptivePanes(
    modifier: Modifier = Modifier,
    landscape: Boolean = isLandscape(),
    left: (@Composable ColumnScope.() -> Unit)? = null,
    right: (@Composable ColumnScope.() -> Unit)? = null,
    leftWeight: Float = 1f,
    middleWeight: Float = 1.25f,
    rightWeight: Float = 1f,
    gap: Dp = 12.dp,
    scroll: Boolean = true,
    middle: @Composable ColumnScope.() -> Unit,
) {
    if (landscape) {
        Row(modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(gap)) {
            if (left != null) Column(Modifier.weight(leftWeight).fillMaxHeight().then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier), content = left)
            Column(Modifier.weight(middleWeight).fillMaxHeight().then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier), content = middle)
            if (right != null) Column(Modifier.weight(rightWeight).fillMaxHeight().then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier), content = right)
        }
    } else {
        Column(modifier.fillMaxWidth().then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)) {
            middle()
            if (left != null) left()
            if (right != null) right()
        }
    }
}
