package com.ramachess.app.ui.components

import android.content.Context
import android.net.Uri
import com.ramachess.app.engine.GameTree

/** Rama Chess Analyser: GIF export comes later (needs the board renderer); null = "not made". */
object GifMaker {
    suspend fun make(context: Context, tree: GameTree, flipped: Boolean): Uri? = null
    val savesToPictures: Boolean get() = false
}
