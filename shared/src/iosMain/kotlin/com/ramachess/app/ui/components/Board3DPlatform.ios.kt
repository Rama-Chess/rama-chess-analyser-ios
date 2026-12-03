// NEVER COMPILED on the Windows laptop - to be checked on the Mac runner.
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.ramachess.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.UIKitView
import com.ramachess.app.data.AppSettings
import com.ramachess.app.data.DiagLog
import com.ramachess.app.engine.Square
import com.ramachess.platform.IosBoard3D
import com.ramachess.platform.IosBoard3DBridge
import com.ramachess.platform.IosBoard3DListener

/** What was last sent to the native board, so a recomposition only sends what changed. */
private class Board3DSent(var anim: Int, var view: String?, var viewReset: Int, var resetTick: Int, var palette: String = "")

/**
 * The iPhone's 3D board: a SceneKit view from the Swift app (IosBoard3DBridge), with Android's loading screen on top
 * until every piece is in. No Swift board linked, or the set fails to load -> the 2D board (like Android's fallback).
 */
@Composable
internal actual fun PlatformChessBoard3D(
    set: Board3DSet,
    frame: Board3DFrame,
    onReady: (() -> Unit)?,
    onSquareTap: (Square) -> Unit,
    modifier: Modifier,
    fallback: @Composable () -> Unit,
) {
    val factory = IosBoard3DBridge.factory
    if (factory == null) {
        fallback()
        return
    }
    // KEYED ON THE SET (as Android): a new set / skin / coordinates = a new native board.
    key(set.key) {
        val board: IosBoard3D = remember { factory.create() }
        var shown by remember { mutableStateOf(false) }
        var failed by remember { mutableStateOf(false) }
        var progress by remember { mutableStateOf(0f) }
        val tap by rememberUpdatedState(onSquareTap)
        val readyCb by rememberUpdatedState(onReady)
        val sent = remember { Board3DSent(frame.animTrigger, null, frame.viewResetTick, frame.resetTick) }
        val listener = remember {
            object : IosBoard3DListener {
                override fun onSquareTap(square: Int) {
                    if (square in 0..63) tap(Square(square % 8, square / 8))
                }
                override fun onLoadProgress(fraction: Double) { progress = fraction.toFloat() }
                override fun onBoardReady() {
                    if (shown) return
                    shown = true
                    progress = 1f
                    readyCb?.invoke()
                }
                override fun onBoardFailed(reason: String) {
                    DiagLog.log("Board3D", "iOS 3D set ${set.id} failed: $reason")
                    failed = true
                }
            }
        }
        LaunchedEffect(Unit) {
            board.loadSet(set.dir, set.material, set.unitsPerSquare, set.coords, listener)
        }
        // A load that never ends goes back to 2D (Android: 60 s).
        LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(60_000)
            if (!shown) failed = true
        }
        LaunchedEffect(failed) {
            // Android: "This 3D set could not load - showing the 2D board." The 3D switch goes off, as there.
            if (failed) AppSettings.updatePieces3dEnabled(false)
        }
        DisposableEffect(Unit) {
            onDispose { board.destroy() }
        }
        if (failed) {
            fallback()
        } else {
            Box(modifier.background(Color(0xFFA0A1A3))) {
                UIKitView(
                    factory = { board.makeView() },
                    modifier = Modifier.fillMaxSize(),
                )
                Loading3DScreen(progress = 0.1f + 0.9f * progress, visible = !shown, modifier = Modifier.fillMaxSize())
            }
            // After every recomposition (Android does the same in AndroidView's update): send the new picture.
            SideEffect { sendFrame(board, frame, sent) }
        }
    }
}

private fun sendFrame(b: IosBoard3D, f: Board3DFrame, s: Board3DSent) {
    if (f.palette != s.palette) { s.palette = f.palette; b.setPalette(f.palette) }
    if (f.animTrigger != s.anim) {
        s.anim = f.animTrigger
        if (f.animFrom >= 0 && f.animTo >= 0) b.animateMove(f.animFrom, f.animTo, f.animMs)
    }
    b.setPosition(f.board, f.flipped)
    b.setMarks(f.selected, f.legal, f.lastFrom, f.lastTo, f.hintFrom, f.hintTo, f.premoveFrom, f.premoveTo, f.check)
    b.setCameraLocked(f.locked)
    val v = s.view
    if (v == null) {
        s.view = f.view
        b.setView(f.view, false)
    } else if (f.view != v || f.viewResetTick != s.viewReset || f.resetTick != s.resetTick) {
        s.view = f.view; s.viewReset = f.viewResetTick; s.resetTick = f.resetTick
        b.setView(f.view, true)
    }
}
