package com.ramachess.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.ramachess.app.engine.Square

/** The desktop preview has no 3D renderer: the 2D board. */
@Composable
internal actual fun PlatformChessBoard3D(
    set: Board3DSet,
    frame: Board3DFrame,
    onReady: (() -> Unit)?,
    onSquareTap: (Square) -> Unit,
    modifier: Modifier,
    fallback: @Composable () -> Unit,
) = fallback()
