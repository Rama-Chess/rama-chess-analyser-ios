package com.ramachess.app.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import com.ramachess.app.data.AppSettings
import com.ramachess.app.data.Sets3d
import com.ramachess.app.engine.ChessGame
import com.ramachess.app.engine.Square
import com.ramachess.app.i18n.t
import com.ramachess.app.ui.theme.IosCard
import com.ramachess.app.ui.theme.IosLabelSecondary
import com.ramachess.app.ui.theme.IosSeparator
import com.ramachess.app.ui.theme.RamaGreen

/**
 * The side a board should take when the thing above it is a **vertical scroll**.
 *
 * In a scroll the height is unbounded, so the only thing bounding a board is the width it is
 * offered — and on a phone held sideways the width is the LONG edge. Every board screen that sized
 * itself that way produced a board taller than the page: you saw the top two or three ranks and had
 * to scroll to play. So take the smallest of three things: the width on offer, the screen's own
 * ceiling for that page ([cap]), and [fraction] of the display height.
 *
 * In portrait the last term is never the smallest, so this changes nothing there.
 */
@Composable
fun boardSide(maxWidth: Dp, cap: Dp = Dp.Infinity, fraction: Float = 0.72f): Dp {
    val screenH = LocalConfiguration.current.screenHeightDp.dp
    return minOf(maxWidth, cap, screenH * fraction)
}

/**
 * The board every screen should call.
 *
 * It sizes the board to a square inside whatever space the caller gives it — a board is a grid of
 * squares, so it must not stretch — and then hands everything to [ChessBoard].
 *
 * It also switches to the Filament 3D board ([ChessBoard3D]) - back since oct26 with DOWNLOADED sets
 * ([Sets3d]) - but only where the screen opts in with [allow3d], the player chose 3D, and the chosen
 * set is on the phone and owned. Anything else is the 2D board: a missing download never means a
 * blank board. The new parameters are last and defaulted, so no call site had to change.
 */
@Composable
fun ChessBoardAuto(
    game: ChessGame,
    flipped: Boolean = false,
    selectedSquare: Square? = null,
    legalMoves: List<Square> = emptyList(),
    lastMove: Pair<Square, Square>? = null,
    hintMove: Pair<Square, Square>? = null,
    arrows: List<BoardArrow> = emptyList(),
    highlights: Map<Square, Color> = emptyMap(),
    badges: Map<Square, String> = emptyMap(),
    arrowMode: Boolean = false,
    coordinates: Boolean = true,
    animTrigger: Int = 0,
    animMove: Pair<Square, Square>? = null,
    onDrawArrow: (Square, Square) -> Unit = { _, _ -> },
    onToggleHighlight: (Square) -> Unit = {},
    onDragMove: (Square, Square) -> Unit = { _, _ -> },
    dragTargets: ((Square) -> List<Square>)? = null,
    onSquareClick: (Square) -> Unit = {},
    lastMoveTint: Color? = null,
    modifier: Modifier = Modifier,
    /**
     * Opt in to 3D. Off by default: 3D draws pieces, squares and the move marks but none of the
     * analysis furniture (arrows, badges, highlights), so on the Analyser, Puzzles or Training it would
     * quietly remove the very things those screens exist to show.
     */
    allow3d: Boolean = false,
    /** Show the small 2D / 3D / Reset strip above the board when 3D is possible here. */
    // Owner, oct26: no buttons on or over the board - the 3D view controls live in Options -> 3D Board.
    showModeBar: Boolean = false,
) {
    val files = if (allow3d) Sets3d.activeFiles() else null
    val use3d = files != null && AppSettings.pieces3dEnabled
    var resetTick by remember { mutableStateOf(0) }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (allow3d && showModeBar && files != null) {
            BoardModeBar(is3d = use3d, onReset = { resetTick++ })
        }
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val cfg = LocalConfiguration.current
            val boundedH = maxHeight.value.isFinite() && maxHeight > 0.dp
            var side = maxWidth
            // Inside a vertical scroll the height is unbounded, so the only thing stopping the board
            // from growing is the width — which on a phone lying on its side is the LONG edge. That
            // gave a board taller than the screen that you had to scroll to see. Cap it at 72% of the
            // display height as well: in portrait (and on a tablet held upright) that ceiling is
            // always above the width and changes nothing, and in landscape it is what keeps the whole
            // board on screen. A parent that does bound the height still wins outright.
            side = if (boundedH) minOf(side, maxHeight) else boardSide(side, cfg.screenWidthDp.dp)
            Box(Modifier.size(side)) {
                if (use3d && files != null) ChessBoard3D(
                    game = game,
                    files = files,
                    flipped = flipped,
                    selectedSquare = selectedSquare,
                    legalMoves = legalMoves,
                    lastMove = lastMove,
                    // The 2D board's hint is often an arrow (Play Bots): 3D shows the first one as its hint.
                    hintMove = hintMove ?: arrows.firstOrNull()?.let { it.from to it.to },
                    animTrigger = animTrigger,
                    animMove = animMove,
                    resetTick = resetTick,
                    onSquareTap = onSquareClick,
                    modifier = Modifier.fillMaxSize(),
                ) else ChessBoard(
                    game = game,
                    flipped = flipped,
                    selectedSquare = selectedSquare,
                    legalMoves = legalMoves,
                    lastMove = lastMove,
                    lastMoveTint = lastMoveTint,
                    hintMove = hintMove,
                    arrows = arrows,
                    highlights = highlights,
                    badges = badges,
                    arrowMode = arrowMode,
                    coordinates = coordinates,
                    animTrigger = animTrigger,
                    animMove = animMove,
                    onDrawArrow = onDrawArrow,
                    onToggleHighlight = onToggleHighlight,
                    onDragMove = onDragMove,
                    dragTargets = dragTargets,
                    onSquareClick = onSquareClick,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * 2D / 3D and "Reset view" over a board that allows 3D. Shown only when a usable set is on the phone,
 * so it never offers something that would not work. Reset appears in 3D only (2D has no camera).
 */
@Composable
fun BoardModeBar(is3d: Boolean, onReset: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        ModeChip(t("2D"), selected = !is3d) { AppSettings.updatePieces3dEnabled(false) }
        ModeChip(t("3D"), selected = is3d) { AppSettings.updatePieces3dEnabled(true) }
        if (is3d) ModeChip(t("Reset view"), selected = false, onClick = onReset)
    }
}

@Composable
private fun ModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.labelMedium.copy(
            color = if (selected) RamaGreen else IosLabelSecondary,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        ),
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(IosCard)
            .border(if (selected) 2.dp else 1.dp, if (selected) RamaGreen else IosSeparator, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 3.dp),
    )
}
