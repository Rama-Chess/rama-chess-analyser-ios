package com.ramachess.app.ui.components

import android.graphics.Paint
import androidx.compose.ui.graphics.NativeCanvas
import com.ramachess.platform.platformDrawText

// iOS port: on Android `drawContext.canvas.nativeCanvas` is an android.graphics.Canvas, and
// ChessBoard.kt calls its drawText(text, x, y, paint). Here the native canvas is Skia's. This
// gives it the same call (it lives in this package so ChessBoard.kt needs no import and stays
// unchanged).
fun NativeCanvas.drawText(text: String, x: Float, y: Float, paint: Paint) {
    platformDrawText(
        canvas = this, text = text, x = x, y = y,
        sizePx = paint.textSize, argb = paint.color, bold = paint.isBoldText,
        antiAlias = paint.isAntiAlias,
        align = when (paint.textAlign) {
            Paint.Align.LEFT -> 0
            Paint.Align.CENTER -> 1
            Paint.Align.RIGHT -> 2
        },
    )
}
