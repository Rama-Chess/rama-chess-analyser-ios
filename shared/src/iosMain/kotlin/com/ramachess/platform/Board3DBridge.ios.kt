// NEVER COMPILED on the Windows laptop - to be checked on the Mac runner.
//
// The iPhone's 3D board (owner nov05: "same to same" as Android, "3D board, good-looking only").
//
// Like the engine ([IosEngineBridge]): the board is drawn in Swift (SceneKit, iosApp/iosApp/Board3DView.swift), and
// the Swift app hands a factory to [IosBoard3DBridge] at start-up:
//     IosBoard3DBridge.shared.factory = Board3DFactory()
// While it is nil every 3D board shows the 2D board, as before.
//
// Plain values only cross the bridge (String / Int / Double / Bool), so the Swift side needs no Kotlin collections.
// Squares: rank * 8 + file (a1 = 0, h8 = 63), -1 = none. All calls come on the main thread.
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.ramachess.platform

import kotlin.concurrent.Volatile
import platform.UIKit.UIView

/** What the board tells the shared code. Implemented in Kotlin; Swift calls it on the main thread. */
interface IosBoard3DListener {
    /** A tap that did not travel, on this square. */
    fun onSquareTap(square: Int)

    /** 0..1 while the models load. */
    fun onLoadProgress(fraction: Double)

    /** Every piece is in and the first picture is on screen. */
    fun onBoardReady()

    /** The set could not load (a missing / broken model, no Metal): the shared code goes back to 2D. */
    fun onBoardFailed(reason: String)
}

/** One native 3D board (one per screen that shows it). */
interface IosBoard3D {
    /** The view to show; the same view on every call. */
    fun makeView(): UIView

    /**
     * Start loading the set in [dir] (king_white.glb ... pawn_black.glb) off the main thread.
     * [material] = "wood" / "marble" / "plastic" (the pieces' skin and the board), [coords] = a-h / 1-8 on the frame.
     */
    fun loadSet(dir: String, material: String, unitsPerSquare: Double, coords: Boolean, listener: IosBoard3DListener)

    /** 64 characters a1, b1 ... h8: FEN letters (white upper case), '.' empty. Same as now = nothing happens. */
    fun setPosition(board: String, flipped: Boolean)

    /** The NEXT [setPosition] slides [from] -> [to] (a played move, a step forward or back), [durationMs] long. */
    fun animateMove(from: Int, to: Int, durationMs: Double)

    /** The marks. [legal] = comma-separated squares. */
    fun setMarks(
        selected: Int, legal: String, lastFrom: Int, lastTo: Int, hintFrom: Int, hintTo: Int,
        premoveFrom: Int, premoveTo: Int, check: Int,
    )

    /** legal, picked, lastMove, premove, check as linear RGB (15 numbers), then mark alpha and last-move alpha. */
    fun setPalette(palette: String)

    /** "clear" / "low" / "top" / "corner". [animated] false = the first view (home framing), true = glide there. */
    fun setView(view: String, animated: Boolean)

    /** Lock camera (Options -> 3D Board): pinch / twist / slide do nothing, taps still play. */
    fun setCameraLocked(locked: Boolean)

    /** The screen closed: stop drawing and let the models go. */
    fun destroy()
}

/** Made by the Swift app. */
interface IosBoard3DFactory {
    fun create(): IosBoard3D
}

object IosBoard3DBridge {
    /** Set once by the Swift app. Null = no 3D board in this build (the 2D board is shown). */
    @Volatile
    var factory: IosBoard3DFactory? = null
}
