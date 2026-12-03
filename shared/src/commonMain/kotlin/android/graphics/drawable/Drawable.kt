package android.graphics.drawable

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF

open class Drawable {
    open val intrinsicWidth: Int get() = -1
    open val intrinsicHeight: Int get() = -1
    protected var boundsRect = RectF()
    fun setBounds(l: Int, t: Int, r: Int, b: Int) { boundsRect = RectF(l.toFloat(), t.toFloat(), r.toFloat(), b.toFloat()) }
    open fun draw(c: Canvas) {}
}

class BitmapDrawable(val bitmap: Bitmap) : Drawable() {
    override val intrinsicWidth: Int get() = bitmap.width
    override val intrinsicHeight: Int get() = bitmap.height
    override fun draw(c: Canvas) { c.drawBitmap(bitmap, null, boundsRect, null) }
}
