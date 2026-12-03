// Rama Chess Analyser - GPL-3.0. Players of a reviewed game: no accounts or bots here, so every side shows its initials.
package com.ramachess.app.ui.review

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

data class ReviewPlayers(
    val whiteName: String, val blackName: String,
    val whiteElo: Int? = null, val blackElo: Int? = null,
) {
    companion object {
        var current by mutableStateOf<ReviewPlayers?>(null)

        /** The Elo tags of the PGN stay as they are; no side is a bot in this app. */
        fun withSource(g: com.ramachess.app.engine.review.ReviewGame): com.ramachess.app.engine.review.ReviewGame = g

        fun model(name: String, isWhite: Boolean, isMe: Boolean): Any? = null

        @Composable
        fun rememberPhoto(name: String, isWhite: Boolean, isMe: Boolean): Any? = null

        suspend fun preloadBitmaps(ctx: Context, white: String, black: String) {}

        /** false = the caller draws the initials. */
        fun drawFace(c: android.graphics.Canvas, name: String, isWhite: Boolean, cx: Float, cy: Float, r: Float): Boolean = false
    }
}
