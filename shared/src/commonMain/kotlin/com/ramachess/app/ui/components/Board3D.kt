package com.ramachess.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.ramachess.app.data.Sets3d
import com.ramachess.app.engine.ChessGame
import com.ramachess.app.engine.Square

// iOS port: the Android 3D board draws with Filament (Android only); the original is in parked-android/.
// Here the same call goes to the platform's own 3D board (Board3DPlatform.kt): SceneKit on the iPhone
// (iosApp/iosApp/Board3DView.swift), the 2D board on the desktop preview - so every screen that asks for 3D works.

/** Android warms the 3D textures here; the iPhone board makes its textures when it loads. */
internal fun warm3dTextures() {}

/** iOS port: SceneKit loads with the board itself, there is nothing to warm first. Null = no progress to show. */
@Composable
fun Board3DWarmup(modifier: Modifier = Modifier, onProgress: (Float?) -> Unit) {
    androidx.compose.runtime.LaunchedEffect(Unit) { onProgress(null) }
}

@Composable
fun ChessBoard3D(
    game: ChessGame,
    files: Sets3d.SetFiles,
    flipped: Boolean = false,
    selectedSquare: Square? = null,
    legalMoves: List<Square> = emptyList(),
    lastMove: Pair<Square, Square>? = null,
    hintMove: Pair<Square, Square>? = null,
    premoveMove: Pair<Square, Square>? = null,
    onReady: (() -> Unit)? = null,
    animTrigger: Int = 0,
    animMove: Pair<Square, Square>? = null,
    resetTick: Int = 0,
    modifier: Modifier = Modifier,
    onSquareTap: (Square) -> Unit = {},
    /** Set = the board must be on screen within this time (online first move), else [onLoadLimit]. */
    loadLimitMs: Long? = null,
    onLoadLimit: (() -> Unit)? = null,
) {
    val shown = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    if (loadLimitMs != null) androidx.compose.runtime.LaunchedEffect(loadLimitMs) {
        kotlinx.coroutines.delay(loadLimitMs)
        if (!shown.value) onLoadLimit?.invoke()
    }
    val onReadyNow: () -> Unit = { shown.value = true; onReady?.invoke() }
    PlatformChessBoard3D(
        set = board3dSet(files),
        frame = board3dFrame(game, files, flipped, selectedSquare, legalMoves, lastMove, hintMove, premoveMove,
            animTrigger, animMove, resetTick),
        onReady = onReadyNow,
        onSquareTap = onSquareTap,
        modifier = modifier,
    ) {
        androidx.compose.runtime.LaunchedEffect(Unit) { onReadyNow() }   // the 2D board is ready at once
        ChessBoard(
            game = game,
            flipped = flipped,
            selectedSquare = selectedSquare,
            legalMoves = legalMoves,
            lastMove = lastMove,
            hintMove = hintMove,
            animTrigger = animTrigger,
            animMove = animMove,
            onSquareClick = onSquareTap,
            modifier = modifier,
        )
    }
}
