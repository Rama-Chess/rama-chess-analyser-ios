// android.graphics.Canvas and friends on Skia, so Android's drawing code (share cards, medals) runs unchanged on iOS.
package android.graphics

import org.jetbrains.skia.Canvas as SkCanvas
import org.jetbrains.skia.ClipMode
import org.jetbrains.skia.ColorFilter as SkColorFilter
import org.jetbrains.skia.ColorMatrix as SkColorMatrix
import org.jetbrains.skia.FilterBlurMode
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Font as SkFont
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle as SkFontStyle
import org.jetbrains.skia.GradientStyle
import org.jetbrains.skia.MaskFilter as SkMaskFilter
import org.jetbrains.skia.Matrix33
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.PaintStrokeCap
import org.jetbrains.skia.PaintStrokeJoin
import org.jetbrains.skia.Paint as SkPaint
import org.jetbrains.skia.Path as SkPath
import org.jetbrains.skia.PathDirection
import org.jetbrains.skia.PathFillMode
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect as SkRect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Shader as SkShader
import org.jetbrains.skia.TextLine
import org.jetbrains.skia.Typeface as SkTypeface

class RectF(@JvmFieldCompat var left: Float = 0f, var top: Float = 0f, var right: Float = 0f, var bottom: Float = 0f) {
    constructor(r: RectF) : this(r.left, r.top, r.right, r.bottom)
    fun width(): Float = right - left
    fun height(): Float = bottom - top
    fun centerX(): Float = (left + right) / 2f
    fun centerY(): Float = (top + bottom) / 2f
    fun set(l: Float, t: Float, r: Float, b: Float) { left = l; top = t; right = r; bottom = b }
    fun inset(dx: Float, dy: Float) { left += dx; top += dy; right -= dx; bottom -= dy }
    fun offset(dx: Float, dy: Float) { left += dx; top += dy; right += dx; bottom += dy }
    val isEmpty: Boolean get() = left >= right || top >= bottom
    fun setEmpty() { left = 0f; top = 0f; right = 0f; bottom = 0f }
    fun set(r: RectF) { left = r.left; top = r.top; right = r.right; bottom = r.bottom }
    fun union(r: RectF) {
        if (r.isEmpty) return
        if (isEmpty) { set(r); return }
        left = minOf(left, r.left); top = minOf(top, r.top); right = maxOf(right, r.right); bottom = maxOf(bottom, r.bottom)
    }
    internal val sk: SkRect get() = SkRect.makeLTRB(left, top, right, bottom)
}

/** Only so the constructor above reads like Android's public fields. */
@Target(AnnotationTarget.VALUE_PARAMETER, AnnotationTarget.PROPERTY)
internal annotation class JvmFieldCompat

class Rect(var left: Int = 0, var top: Int = 0, var right: Int = 0, var bottom: Int = 0) {
    fun width(): Int = right - left
    fun height(): Int = bottom - top
    internal val sk: SkRect get() = SkRect.makeLTRB(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())
}

class Matrix {
    internal var skia: Matrix33 = Matrix33.IDENTITY
    fun reset() { skia = Matrix33.IDENTITY }
    fun setScale(sx: Float, sy: Float) { skia = Matrix33.makeScale(sx, sy) }
    fun setTranslate(dx: Float, dy: Float) { skia = Matrix33.makeTranslate(dx, dy) }
    fun setRotate(degrees: Float) { skia = Matrix33.makeRotate(degrees) }
    fun setValues(v: FloatArray) { skia = Matrix33(*v.copyOf(9)) }
    fun getValues(v: FloatArray) { skia.mat.copyInto(v, 0, 0, 9) }
    fun set(m: Matrix) { skia = m.skia }
    fun postConcat(m: Matrix): Boolean { skia = m.skia.makeConcat(skia); return true }
    fun preConcat(m: Matrix): Boolean { skia = skia.makeConcat(m.skia); return true }
    fun postScale(sx: Float, sy: Float): Boolean { skia = Matrix33.makeScale(sx, sy).makeConcat(skia); return true }
    fun postTranslate(dx: Float, dy: Float): Boolean { skia = Matrix33.makeTranslate(dx, dy).makeConcat(skia); return true }
    fun postRotate(degrees: Float): Boolean { skia = Matrix33.makeRotate(degrees).makeConcat(skia); return true }
    fun preScale(sx: Float, sy: Float): Boolean { skia = skia.makeConcat(Matrix33.makeScale(sx, sy)); return true }
    fun preTranslate(dx: Float, dy: Float): Boolean { skia = skia.makeConcat(Matrix33.makeTranslate(dx, dy)); return true }

    /** [r] becomes the bounding box of itself after this matrix. */
    fun mapRect(r: RectF): Boolean {
        val m = skia.mat
        val xs = FloatArray(4); val ys = FloatArray(4)
        listOf(r.left to r.top, r.right to r.top, r.right to r.bottom, r.left to r.bottom).forEachIndexed { i, (x, y) ->
            xs[i] = m[0] * x + m[1] * y + m[2]
            ys[i] = m[3] * x + m[4] * y + m[5]
        }
        r.set(xs.min(), ys.min(), xs.max(), ys.max())
        return true
    }
}

open class Shader {
    enum class TileMode { CLAMP, REPEAT, MIRROR }

    internal var local: Matrix? = null
    fun setLocalMatrix(m: Matrix?) { local = m }
    internal open fun make(): SkShader? = null
    internal fun style(t: TileMode) = GradientStyle(tile(t), true, local?.skia)
    internal fun tile(t: TileMode) = when (t) {
        TileMode.CLAMP -> FilterTileMode.CLAMP
        TileMode.REPEAT -> FilterTileMode.REPEAT
        TileMode.MIRROR -> FilterTileMode.MIRROR
    }
}

class LinearGradient(private val x0: Float, private val y0: Float, private val x1: Float, private val y1: Float,
                     private val colors: IntArray, private val stops: FloatArray?, private val tileMode: TileMode) : Shader() {
    constructor(x0: Float, y0: Float, x1: Float, y1: Float, c0: Int, c1: Int, tileMode: TileMode) :
        this(x0, y0, x1, y1, intArrayOf(c0, c1), null, tileMode)
    override fun make(): SkShader = SkShader.makeLinearGradient(x0, y0, x1, y1, colors, stops, style(tileMode))
}

class RadialGradient(private val cx: Float, private val cy: Float, private val r: Float,
                     private val colors: IntArray, private val stops: FloatArray?, private val tileMode: TileMode) : Shader() {
    constructor(cx: Float, cy: Float, r: Float, c0: Int, c1: Int, tileMode: TileMode) :
        this(cx, cy, r, intArrayOf(c0, c1), null, tileMode)
    override fun make(): SkShader = SkShader.makeRadialGradient(cx, cy, r, colors, stops, style(tileMode))
}

class SweepGradient(private val cx: Float, private val cy: Float, private val colors: IntArray, private val stops: FloatArray?) : Shader() {
    constructor(cx: Float, cy: Float, c0: Int, c1: Int) : this(cx, cy, intArrayOf(c0, c1), null)
    override fun make(): SkShader = SkShader.makeSweepGradient(cx, cy, 0f, 360f, colors, stops, style(TileMode.CLAMP))
}

class BitmapShader(private val b: Bitmap, private val tx: TileMode, private val ty: TileMode) : Shader() {
    override fun make(): SkShader = b.image().makeShader(tile(tx), tile(ty), SamplingMode.CATMULL_ROM, local?.skia)
}

class BlurMaskFilter(val radius: Float, val blur: Blur) {
    enum class Blur { NORMAL, SOLID, OUTER, INNER }
    internal fun make(): SkMaskFilter = SkMaskFilter.makeBlur(
        when (blur) { Blur.NORMAL -> FilterBlurMode.NORMAL; Blur.SOLID -> FilterBlurMode.SOLID; Blur.OUTER -> FilterBlurMode.OUTER; Blur.INNER -> FilterBlurMode.INNER },
        radius * 0.57735f + 0.5f)   // Android's radius -> Skia's sigma, Android's own formula
}

class ColorMatrix(values: FloatArray? = null) {
    private val m: FloatArray = values?.copyOf() ?: floatArrayOf(1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)
    val array: FloatArray get() = m
    fun set(values: FloatArray) { values.copyInto(m) }
    /** Android: this = [other] x this (both as 5 x 5 with a last row 0 0 0 0 1). */
    fun postConcat(other: ColorMatrix) {
        val a = other.array; val b = m.copyOf(); val r = FloatArray(20)
        for (row in 0 until 4) for (col in 0 until 5) {
            var v = if (col == 4) a[row * 5 + 4] else 0f
            for (k in 0 until 4) v += a[row * 5 + k] * b[k * 5 + col]
            r[row * 5 + col] = v
        }
        r.copyInto(m)
    }
    fun preConcat(other: ColorMatrix) { val t = ColorMatrix(other.array); t.postConcat(this); t.array.copyInto(m) }

    fun setSaturation(sat: Float) {
        val inv = 1f - sat
        val r = 0.213f * inv; val g = 0.715f * inv; val b = 0.072f * inv
        set(floatArrayOf(r + sat, g, b, 0f, 0f, r, g + sat, b, 0f, 0f, r, g, b + sat, 0f, 0f, 0f, 0f, 0f, 1f, 0f))
    }
}

class ColorMatrixColorFilter(private val cm: ColorMatrix) {
    constructor(values: FloatArray) : this(ColorMatrix(values))
    // Android's offsets are 0..255, Skia's 0..1
    internal fun make(): SkColorFilter {
        val v = cm.array.copyOf()
        for (i in intArrayOf(4, 9, 14, 19)) v[i] = v[i] / 255f
        return SkColorFilter.makeMatrix(SkColorMatrix(*v))
    }
}

class PointF(var x: Float = 0f, var y: Float = 0f) { fun set(nx: Float, ny: Float) { x = nx; y = ny } }

class Path {
    enum class FillType { WINDING, EVEN_ODD, INVERSE_WINDING, INVERSE_EVEN_ODD }
    enum class Direction { CW, CCW }

    internal val sk = SkPath()
    var fillType: FillType = FillType.WINDING
        set(v) {
            field = v
            sk.fillMode = when (v) {
                FillType.WINDING -> PathFillMode.WINDING
                FillType.EVEN_ODD -> PathFillMode.EVEN_ODD
                FillType.INVERSE_WINDING -> PathFillMode.INVERSE_WINDING
                FillType.INVERSE_EVEN_ODD -> PathFillMode.INVERSE_EVEN_ODD
            }
        }

    fun moveTo(x: Float, y: Float) { sk.moveTo(x, y) }
    fun lineTo(x: Float, y: Float) { sk.lineTo(x, y) }
    fun quadTo(x1: Float, y1: Float, x2: Float, y2: Float) { sk.quadTo(x1, y1, x2, y2) }
    fun cubicTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) { sk.cubicTo(x1, y1, x2, y2, x3, y3) }
    fun close() { sk.closePath() }
    fun reset() { sk.reset() }
    private fun dir(d: Direction) = if (d == Direction.CW) PathDirection.CLOCKWISE else PathDirection.COUNTER_CLOCKWISE
    fun addRect(r: RectF, d: Direction) { sk.addRect(r.sk, dir(d)) }
    fun addCircle(x: Float, y: Float, r: Float, d: Direction) { sk.addCircle(x, y, r, dir(d)) }
    fun addOval(r: RectF, d: Direction) { sk.addOval(r.sk, dir(d)) }
    fun addRoundRect(r: RectF, rx: Float, ry: Float, d: Direction) { sk.addRRect(RRect.makeLTRB(r.left, r.top, r.right, r.bottom, rx, ry), dir(d)) }
}

class Canvas private constructor(private val c: SkCanvas, val width: Int, val height: Int, private val keep: Bitmap?) {
    constructor(bitmap: Bitmap) : this(SkCanvas(bitmap.skia), bitmap.width, bitmap.height, bitmap)
    /** A Compose canvas's native (Skia) canvas, for code that draws on Android's Canvas. */
    constructor(native: SkCanvas) : this(native, 0, 0, null)

    fun saveLayer(l: Float, t: Float, r: Float, b: Float, p: Paint?): Int = c.saveLayer(l, t, r, b, p?.toSkia())
    fun saveLayer(bounds: RectF?, p: Paint?): Int = c.saveLayer(bounds?.sk, p?.toSkia())
    fun restoreToCount(count: Int) { c.restoreToCount(count) }
    fun saveLayerAlpha(bounds: RectF?, alpha: Int): Int = c.saveLayer(bounds?.sk, org.jetbrains.skia.Paint().apply { this.alpha = alpha.coerceIn(0, 255) })
    fun saveLayerAlpha(l: Float, t: Float, r: Float, b: Float, alpha: Int): Int = saveLayerAlpha(RectF(l, t, r, b), alpha)
    fun concat(m: Matrix?) { if (m != null) c.concat(m.skia) }

    fun drawColor(color: Int) { c.clear(color) }
    fun drawRect(l: Float, t: Float, r: Float, b: Float, p: Paint) { c.drawRect(SkRect.makeLTRB(l, t, r, b), p.toSkia()) }
    fun drawRect(r: RectF, p: Paint) { c.drawRect(r.sk, p.toSkia()) }
    fun drawRoundRect(r: RectF, rx: Float, ry: Float, p: Paint) { c.drawRRect(RRect.makeLTRB(r.left, r.top, r.right, r.bottom, rx, ry), p.toSkia()) }
    fun drawCircle(cx: Float, cy: Float, r: Float, p: Paint) { c.drawCircle(cx, cy, r, p.toSkia()) }
    fun drawOval(r: RectF, p: Paint) { c.drawOval(r.sk, p.toSkia()) }
    fun drawLine(x0: Float, y0: Float, x1: Float, y1: Float, p: Paint) { c.drawLine(x0, y0, x1, y1, p.toSkia()) }
    fun drawArc(r: RectF, start: Float, sweep: Float, useCenter: Boolean, p: Paint) {
        c.drawArc(r.left, r.top, r.right, r.bottom, start, sweep, useCenter, p.toSkia())
    }
    fun drawPath(path: Path, p: Paint) { c.drawPath(path.sk, p.toSkia()) }

    fun drawText(s: String, x: Float, y: Float, p: Paint) { p.drawTextOn(c, s, x, y) }

    fun drawBitmap(b: Bitmap, left: Float, top: Float, p: Paint?) {
        c.drawImage(b.image(), left, top, p?.toSkia() ?: SkPaint())
    }
    fun drawBitmap(b: Bitmap, src: Rect?, dst: RectF, p: Paint?) {
        c.drawImageRect(b.image(), src?.sk ?: SkRect.makeWH(b.width.toFloat(), b.height.toFloat()), dst.sk, SamplingMode.CATMULL_ROM, p?.toSkia() ?: SkPaint(), true)
    }
    fun drawBitmap(b: Bitmap, src: Rect?, dst: Rect, p: Paint?) {
        c.drawImageRect(b.image(), src?.sk ?: SkRect.makeWH(b.width.toFloat(), b.height.toFloat()), dst.sk, SamplingMode.CATMULL_ROM, p?.toSkia() ?: SkPaint(), true)
    }
    fun drawBitmap(b: Bitmap, m: Matrix, p: Paint?) {
        c.save(); c.concat(m.skia)
        c.drawImageRect(b.image(), SkRect.makeWH(b.width.toFloat(), b.height.toFloat()), SkRect.makeWH(b.width.toFloat(), b.height.toFloat()), SamplingMode.CATMULL_ROM, p?.toSkia() ?: SkPaint(), true)
        c.restore()
    }

    fun save(): Int = c.save()
    fun restore() { c.restore() }
    fun translate(dx: Float, dy: Float) { c.translate(dx, dy) }
    fun scale(sx: Float, sy: Float) { c.scale(sx, sy) }
    fun scale(sx: Float, sy: Float, px: Float, py: Float) { c.translate(px, py); c.scale(sx, sy); c.translate(-px, -py) }
    fun rotate(degrees: Float) { c.rotate(degrees) }
    fun rotate(degrees: Float, px: Float, py: Float) { c.translate(px, py); c.rotate(degrees); c.translate(-px, -py) }
    fun clipRect(r: RectF) { c.clipRect(r.sk, ClipMode.INTERSECT, true) }
    fun clipRect(l: Float, t: Float, r: Float, b: Float) { c.clipRect(SkRect.makeLTRB(l, t, r, b), ClipMode.INTERSECT, true) }
    fun clipPath(path: Path) { c.clipPath(path.sk, ClipMode.INTERSECT, true) }
}

// ── Paint helpers shared with Paint.kt ─────────────────────────────────

internal fun defaultFace(bold: Boolean, italic: Boolean): SkTypeface? = FontMgr.default.matchFamilyStyle(null,
    when { bold && italic -> SkFontStyle.BOLD_ITALIC; bold -> SkFontStyle.BOLD; italic -> SkFontStyle.ITALIC; else -> SkFontStyle.NORMAL })

internal fun Paint.skFont(): SkFont = SkFont(typeface?.skia ?: defaultFace(isBoldText, typeface?.isItalic == true), textSize)

/** Text width with Android's letterSpacing (em), which applies after every character. */
internal fun Paint.skWidth(s: String): Float {
    if (s.isEmpty()) return 0f
    val w = TextLine.make(s, skFont()).width
    return w + letterSpacing * textSize * s.length
}

internal fun Paint.drawTextOn(c: SkCanvas, s: String, x: Float, y: Float) {
    if (s.isEmpty()) return
    val font = skFont()
    val total = skWidth(s)
    var left = when (textAlign) {
        Paint.Align.CENTER -> x - total / 2f
        Paint.Align.RIGHT -> x - total
        Paint.Align.LEFT -> x
    }
    val paint = toSkia()
    val extra = letterSpacing * textSize
    if (extra == 0f) { c.drawTextLine(TextLine.make(s, font), left, y, paint); return }
    var i = 0
    while (i < s.length) {
        val n = if (s[i].isHighSurrogate() && i + 1 < s.length) 2 else 1
        val line = TextLine.make(s.substring(i, i + n), font)
        c.drawTextLine(line, left, y, paint)
        left += line.width + extra
        i += n
    }
}

internal fun Paint.toSkia(): SkPaint = SkPaint().also { sp ->
    sp.isAntiAlias = isAntiAlias
    sp.color = color
    sp.mode = when (style) {
        Paint.Style.FILL -> PaintMode.FILL
        Paint.Style.STROKE -> PaintMode.STROKE
        Paint.Style.FILL_AND_STROKE -> PaintMode.STROKE_AND_FILL
    }
    sp.strokeWidth = strokeWidth
    sp.strokeCap = when (strokeCap) { Paint.Cap.ROUND -> PaintStrokeCap.ROUND; Paint.Cap.SQUARE -> PaintStrokeCap.SQUARE; Paint.Cap.BUTT -> PaintStrokeCap.BUTT }
    sp.strokeJoin = when (strokeJoin) { Paint.Join.ROUND -> PaintStrokeJoin.ROUND; Paint.Join.BEVEL -> PaintStrokeJoin.BEVEL; Paint.Join.MITER -> PaintStrokeJoin.MITER }
    shader?.make()?.let { sp.shader = it }
    maskFilter?.let { sp.maskFilter = it.make() }
    colorFilter?.let { sp.colorFilter = it.make() }
    shadow?.let { s -> sp.imageFilter = org.jetbrains.skia.ImageFilter.makeDropShadow(s[1], s[2], s[0] * 0.5f, s[0] * 0.5f, s[3].toRawBits(), null, null) }
}
