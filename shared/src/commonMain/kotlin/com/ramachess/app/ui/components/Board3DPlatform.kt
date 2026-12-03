package com.ramachess.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ramachess.app.data.AppSettings
import com.ramachess.app.data.Board3DTuning
import com.ramachess.app.data.Sets3d
import com.ramachess.app.engine.ChessGame
import com.ramachess.app.engine.Square

// iOS port (nov05): the platform half of the 3D board.
//
// [ChessBoard3D] (Board3D.kt, same signature as Android) turns its arguments into one plain [Board3DFrame] and hands it
// to [PlatformChessBoard3D]. iOS draws it natively (SceneKit, iosApp/iosApp/Board3DView.swift, through the
// IosBoard3DBridge in iosMain); the desktop preview, and an iPhone build without the Swift board, show the 2D board.
// Everything that can be plain Kotlin (what to send, the check square, the mark colours) is here, so the Windows
// gates compile it.

/** The downloaded set the native board loads: its folder and how big its models are. */
internal class Board3DSet(
    val id: String,
    val version: Int,
    /** Absolute folder with king_white.glb ... pawn_black.glb. */
    val dir: String,
    /** set.json's model units per square, 0 = unknown (the board then uses standard Staunton heights). */
    val unitsPerSquare: Double,
    /** "wood", "marble" or "plastic" ([AppSettings.pieces3dMaterial]). */
    val material: String,
    val coords: Boolean,
) {
    /** A new value = a new native board (models are cached per set, skin and board look). */
    val key: String get() = "$id:$version:$material:$coords"
}

/**
 * One picture of the board, as plain values. Squares are numbered rank * 8 + file (a1 = 0, h8 = 63), -1 = none.
 * [board] = 64 characters in that order: FEN letters (white upper case), '.' for empty.
 */
internal class Board3DFrame(
    val board: String,
    val flipped: Boolean,
    val selected: Int,
    /** Legal target squares, comma separated ("" = none). */
    val legal: String,
    val lastFrom: Int,
    val lastTo: Int,
    val hintFrom: Int,
    val hintTo: Int,
    val premoveFrom: Int,
    val premoveTo: Int,
    /** The side to move's king when it is in check. */
    val check: Int,
    /** A new value = slide [animFrom] -> [animTo] into this position. */
    val animTrigger: Int,
    val animFrom: Int,
    val animTo: Int,
    /** One move's length in 3D (Android: the piece-speed pick x 1.6, at least 260 ms). */
    val animMs: Double,
    val resetTick: Int,
    /** "clear" (View 1), "low", "top", "corner" ([AppSettings.board3dView]). */
    val view: String,
    val viewResetTick: Int,
    val locked: Boolean,
    /** legal, picked, lastMove, premove, check (5 x linear RGB), then the mark alpha and the last-move alpha. */
    val palette: String,
)

internal fun sq3d(s: Square?): Int = if (s == null || !s.isValid()) -1 else s.rank * 8 + s.file

internal fun board3dSet(files: Sets3d.SetFiles): Board3DSet = Board3DSet(
    id = files.id,
    version = files.version,
    dir = files.dir.absolutePath,
    unitsPerSquare = (files.layout?.unitsPerSquare ?: 0f).toDouble(),
    material = AppSettings.pieces3dMaterial,
    coords = AppSettings.boardCoords,
)

internal fun board3dFrame(
    game: ChessGame,
    files: Sets3d.SetFiles,
    flipped: Boolean,
    selectedSquare: Square?,
    legalMoves: List<Square>,
    lastMove: Pair<Square, Square>?,
    hintMove: Pair<Square, Square>?,
    premoveMove: Pair<Square, Square>?,
    animTrigger: Int,
    animMove: Pair<Square, Square>?,
    resetTick: Int,
): Board3DFrame {
    val sb = StringBuilder(64)
    for (rank in 0 until 8) for (file in 0 until 8) sb.append(game.getPiece(Square(file, rank))?.symbol ?: '.')
    // A played move comes with animMove = null: it slides the last move (Android, owner nov05: every move animates).
    val anim = animMove ?: lastMove
    val material = AppSettings.pieces3dMaterial
    val pal = Board3DTuning.markPalette(files.id, material)
    val palette = (pal.legal.toList() + pal.picked.toList() + pal.lastMove.toList() + pal.premove.toList() +
        Board3DTuning.CHECK_RED.toList() + listOf(pal.alpha, Board3DTuning.LAST_MOVE_TO_DARK)).joinToString(",")
    return Board3DFrame(
        board = sb.toString(),
        flipped = flipped,
        selected = sq3d(selectedSquare),
        legal = legalMoves.map { sq3d(it) }.filter { it >= 0 }.joinToString(","),
        lastFrom = sq3d(lastMove?.first), lastTo = sq3d(lastMove?.second),
        hintFrom = sq3d(hintMove?.first), hintTo = sq3d(hintMove?.second),
        premoveFrom = sq3d(premoveMove?.first), premoveTo = sq3d(premoveMove?.second),
        check = sq3d(checkedKing3d(game)),
        animTrigger = animTrigger,
        animFrom = sq3d(anim?.first), animTo = sq3d(anim?.second),
        animMs = (AppSettings.moveAnimMs().toDouble() * 1.6).coerceAtLeast(260.0),
        resetTick = resetTick,
        view = AppSettings.board3dView,
        viewResetTick = AppSettings.board3dResetTick,
        locked = AppSettings.board3dLock,
        palette = palette,
    )
}

/** The square of the side to move's king when it is in check, else null. */
internal fun checkedKing3d(game: ChessGame): Square? {
    if (!game.isInCheck(game.turn)) return null
    for (r in 0 until 8) for (f in 0 until 8) {
        val p = game.getPiece(Square(f, r)) ?: continue
        if (p.color == game.turn && p.type.lowercaseChar() == 'k') return Square(f, r)
    }
    return null
}

/**
 * The platform's 3D board. [fallback] draws the 2D board: the desktop always uses it, iOS when no native board is
 * linked or the set could not load.
 */
@Composable
internal expect fun PlatformChessBoard3D(
    set: Board3DSet,
    frame: Board3DFrame,
    onReady: (() -> Unit)?,
    onSquareTap: (Square) -> Unit,
    modifier: Modifier,
    fallback: @Composable () -> Unit,
)

/** The loading screen while the 3D models are read (Android's Loading3D, owner nov04 "professional"). */
@Composable
internal fun Loading3DScreen(progress: Float, visible: Boolean, modifier: Modifier = Modifier) {
    AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut(tween(350)), modifier = modifier) {
        var tenths by remember { mutableStateOf(0) }
        LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(100); tenths++ } }
        val green = Color(0xFF00A86B)
        val p by animateFloatAsState(progress.coerceIn(0f, 1f), label = "load3d")
        Column(
            Modifier.fillMaxSize().background(Color.White),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CircularProgressIndicator(progress = { p }, color = green, strokeWidth = 3.dp, modifier = Modifier.size(40.dp))
            Spacer(Modifier.size(14.dp))
            Text(com.ramachess.app.i18n.t("Loading 3D board…"), color = Color(0xFF1C1C1E),
                fontFamily = com.ramachess.app.ui.theme.PoppinsFont, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Text(com.ramachess.app.i18n.t("Setting up the pieces"), color = Color(0xFF6B7280),
                fontFamily = com.ramachess.app.ui.theme.PoppinsFont, fontSize = 13.sp)
            Spacer(Modifier.size(12.dp))
            LinearProgressIndicator(progress = { p }, color = green, trackColor = Color(0xFFE5E7EB),
                modifier = Modifier.size(200.dp, 6.dp))
            Spacer(Modifier.size(6.dp))
            Text("${(p * 100).toInt()}%  ·  ${tenths / 10}.${tenths % 10} s", color = Color(0xFF1C1C1E),
                fontFamily = com.ramachess.app.ui.theme.PoppinsFont, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
    }
}
