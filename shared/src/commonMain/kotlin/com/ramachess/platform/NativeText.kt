package com.ramachess.platform

import androidx.compose.ui.graphics.NativeCanvas

/**
 * Draws one line of text on the native (Skia) canvas with its baseline at ([x], [y]).
 * [align]: 0 = x is the left edge, 1 = x is the centre, 2 = x is the right edge.
 */
expect fun platformDrawText(
    canvas: NativeCanvas, text: String, x: Float, y: Float,
    sizePx: Float, argb: Int, bold: Boolean, antiAlias: Boolean, align: Int,
)

/** [0] = width of [text], [1] = ascent (negative), [2] = descent (positive), all in pixels. */
expect fun platformTextMetrics(text: String, sizePx: Float, bold: Boolean): FloatArray
