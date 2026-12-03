// NEVER COMPILED on the Windows laptop. It is the same code as NativeText.desktop.kt (which does
// compile): both platforms draw with Skia.
package com.ramachess.platform

import androidx.compose.ui.graphics.NativeCanvas
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.Paint
import org.jetbrains.skia.TextLine
import org.jetbrains.skia.Typeface

private val regular: Typeface? by lazy { FontMgr.default.matchFamilyStyle(null, FontStyle.NORMAL) }
private val boldFace: Typeface? by lazy { FontMgr.default.matchFamilyStyle(null, FontStyle.BOLD) }

private fun fontOf(sizePx: Float, bold: Boolean): Font = Font(if (bold) boldFace else regular, sizePx)

actual fun platformDrawText(
    canvas: NativeCanvas, text: String, x: Float, y: Float,
    sizePx: Float, argb: Int, bold: Boolean, antiAlias: Boolean, align: Int,
) {
    val line = TextLine.make(text, fontOf(sizePx, bold))
    val left = when (align) {
        1 -> x - line.width / 2f
        2 -> x - line.width
        else -> x
    }
    val paint = Paint().apply { color = argb; isAntiAlias = antiAlias }
    canvas.drawTextLine(line, left, y, paint)
}

actual fun platformTextMetrics(text: String, sizePx: Float, bold: Boolean): FloatArray {
    val font = fontOf(sizePx, bold)
    val m = font.metrics
    val width = if (text.isEmpty()) 0f else TextLine.make(text, font).width
    return floatArrayOf(width, m.ascent, m.descent)
}
