// Look-alikes of android.graphics.Paint / Typeface / Color, for the few places where the app
// draws text straight onto the native canvas (board coordinates, badges). Text is really measured
// and drawn, through Skia: see com.ramachess.platform.platformDrawText.
package android.graphics

import com.ramachess.platform.platformTextMetrics

class Typeface internal constructor(val isBold: Boolean, val isItalic: Boolean, internal val skia: org.jetbrains.skia.Typeface? = null) {
    val style: Int get() = (if (isBold) BOLD else 0) or (if (isItalic) ITALIC else 0)

    companion object {
        const val NORMAL = 0
        const val BOLD = 1
        const val ITALIC = 2
        const val BOLD_ITALIC = 3

        val DEFAULT: Typeface = Typeface(false, false)
        val DEFAULT_BOLD: Typeface = Typeface(true, false)
        val SANS_SERIF: Typeface = DEFAULT
        val MONOSPACE: Typeface = DEFAULT

        fun create(family: Typeface?, style: Int): Typeface = Typeface(style and BOLD != 0, style and ITALIC != 0, family?.skia)
        /** A real font from its file bytes; null when they cannot be read. */
        internal fun fromBytes(bytes: ByteArray?, bold: Boolean = false): Typeface? = bytes?.let { b ->
            runCatching { org.jetbrains.skia.FontMgr.default.makeFromData(org.jetbrains.skia.Data.makeFromBytes(b)) }.getOrNull()?.let { Typeface(bold, false, it) }
        }
        fun create(familyName: String?, style: Int): Typeface = Typeface(style and BOLD != 0, style and ITALIC != 0)
        fun defaultFromStyle(style: Int): Typeface = create(DEFAULT, style)
    }
}

open class Paint(flags: Int = 0) {
    class FontMetrics { var top = 0f; var ascent = 0f; var descent = 0f; var bottom = 0f; var leading = 0f }
    private val startFlags = flags
    enum class Align { LEFT, CENTER, RIGHT }
    enum class Style { FILL, STROKE, FILL_AND_STROKE }

    var isAntiAlias: Boolean = flags and ANTI_ALIAS_FLAG != 0
    var textSize: Float = 12f
    var color: Int = Color.BLACK
    var alpha: Int
        get() = (color ushr 24) and 0xFF
        set(v) { color = (color and 0x00FFFFFF) or ((v and 0xFF) shl 24) }
    var typeface: Typeface? = null
    var textAlign: Align = Align.LEFT
    var style: Style = Style.FILL
    var strokeWidth: Float = 0f
    var isFakeBoldText: Boolean = false
    var letterSpacing: Float = 0f
    enum class Cap { BUTT, ROUND, SQUARE }
    enum class Join { MITER, ROUND, BEVEL }
    var strokeCap: Cap = Cap.BUTT
    var strokeJoin: Join = Join.MITER
    var shader: Shader? = null
    var maskFilter: BlurMaskFilter? = null
    var colorFilter: ColorMatrixColorFilter? = null
    var isFilterBitmap: Boolean = false
    var isSubpixelText: Boolean = false

    /** A copy of [other] (Android: new Paint(paint)). */
    constructor(other: Paint) : this(if (other.isAntiAlias) ANTI_ALIAS_FLAG else 0) {
        textSize = other.textSize; color = other.color; typeface = other.typeface; textAlign = other.textAlign
        shader = other.shader; maskFilter = other.maskFilter; colorFilter = other.colorFilter; strokeCap = other.strokeCap; strokeJoin = other.strokeJoin
        style = other.style; strokeWidth = other.strokeWidth; isFakeBoldText = other.isFakeBoldText; letterSpacing = other.letterSpacing
    }

    private val bold: Boolean get() = typeface?.isBold == true || isFakeBoldText

    /** Width of [text] in pixels. */
    fun measureText(text: String): Float = skWidth(text)

    /** How many characters of [text] fit in [maxWidth] (from the start; [measureForwards] false = from the end). */
    fun breakText(text: String, measureForwards: Boolean, maxWidth: Float, measuredWidth: FloatArray?): Int {
        var n = text.length
        fun part(k: Int) = if (measureForwards) text.substring(0, k) else text.substring(text.length - k)
        while (n > 0 && skWidth(part(n)) > maxWidth) n--
        measuredWidth?.let { if (it.isNotEmpty()) it[0] = skWidth(part(n)) }
        return n
    }

    /** Distance above the baseline (negative), as on Android. */
    fun ascent(): Float = platformTextMetrics("", textSize, bold)[1]

    /** Distance below the baseline (positive). */
    fun descent(): Float = platformTextMetrics("", textSize, bold)[2]

    internal var shadow: FloatArray? = null   // radius, dx, dy, colour
    fun setShadowLayer(radius: Float, dx: Float, dy: Float, shadowColor: Int) { shadow = floatArrayOf(radius, dx, dy, Float.fromBits(shadowColor)) }
    fun clearShadowLayer() { shadow = null }

    val fontMetrics: FontMetrics get() {
        val m = skFont().metrics
        return FontMetrics().apply { top = m.top; ascent = m.ascent; descent = m.descent; bottom = m.bottom; leading = m.leading }
    }

    fun reset() {
        isAntiAlias = startFlags and ANTI_ALIAS_FLAG != 0; textSize = 12f; color = Color.BLACK; typeface = null
        textAlign = Align.LEFT; style = Style.FILL; strokeWidth = 0f; isFakeBoldText = false; letterSpacing = 0f
        strokeCap = Cap.BUTT; strokeJoin = Join.MITER; shader = null; maskFilter = null; colorFilter = null; shadow = null
    }

    internal val isBoldText: Boolean get() = bold

    companion object {
        const val ANTI_ALIAS_FLAG = 1
        const val FILTER_BITMAP_FLAG = 2
        const val SUBPIXEL_TEXT_FLAG = 128
    }
}

object Color {
    const val BLACK = -0x1000000
    const val WHITE = -0x1
    const val TRANSPARENT = 0
    const val RED = -0x10000
    const val GREEN = -0xff0100
    const val BLUE = -0xffff01
    const val GRAY = -0x777778
    const val YELLOW = -0x100

    fun argb(alpha: Int, red: Int, green: Int, blue: Int): Int =
        ((alpha and 0xFF) shl 24) or ((red and 0xFF) shl 16) or ((green and 0xFF) shl 8) or (blue and 0xFF)

    fun rgb(red: Int, green: Int, blue: Int): Int = argb(255, red, green, blue)
    fun alpha(color: Int): Int = color ushr 24
    fun red(color: Int): Int = (color shr 16) and 0xFF
    fun green(color: Int): Int = (color shr 8) and 0xFF
    fun blue(color: Int): Int = color and 0xFF

    /** Android's RGB -> HSV: hue 0..360, saturation and value 0..1, written into [hsv]. */
    fun colorToHSV(color: Int, hsv: FloatArray) {
        val r = red(color) / 255f; val g = green(color) / 255f; val b = blue(color) / 255f
        val max = maxOf(r, g, b); val min = minOf(r, g, b); val dlt = max - min
        var hue = when {
            dlt == 0f -> 0f
            max == r -> 60f * (((g - b) / dlt) % 6f)
            max == g -> 60f * (((b - r) / dlt) + 2f)
            else -> 60f * (((r - g) / dlt) + 4f)
        }
        if (hue < 0f) hue += 360f
        hsv[0] = hue; hsv[1] = if (max == 0f) 0f else dlt / max; hsv[2] = max
    }

    fun HSVToColor(hsv: FloatArray): Int = HSVToColor(255, hsv)
    fun HSVToColor(alpha: Int, hsv: FloatArray): Int {
        val h = ((hsv[0] % 360f) + 360f) % 360f; val s = hsv[1].coerceIn(0f, 1f); val v = hsv[2].coerceIn(0f, 1f)
        val c = v * s; val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f)); val m = v - c
        val (r, g, b) = when ((h / 60f).toInt()) { 0 -> Triple(c, x, 0f); 1 -> Triple(x, c, 0f); 2 -> Triple(0f, c, x); 3 -> Triple(0f, x, c); 4 -> Triple(x, 0f, c); else -> Triple(c, 0f, x) }
        return argb(alpha, ((r + m) * 255f + 0.5f).toInt(), ((g + m) * 255f + 0.5f).toInt(), ((b + m) * 255f + 0.5f).toInt())
    }

    /** "#RRGGBB" or "#AARRGGBB". */
    fun parseColor(colorString: String): Int {
        require(colorString.startsWith("#")) { "Unknown color" }
        val v = colorString.substring(1).toLong(16)
        return when (colorString.length) {
            7 -> (v or 0xFF000000L).toInt()
            9 -> v.toInt()
            else -> throw IllegalArgumentException("Unknown color")
        }
    }
}
