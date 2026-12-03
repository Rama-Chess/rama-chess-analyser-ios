// android.graphics.Bitmap / BitmapFactory on Skia: real pixels, real decode and encode, on iOS and the desktop test build alike.
package android.graphics

import jcompat.io.InputStream
import jcompat.io.OutputStream
import org.jetbrains.skia.Bitmap as SkBitmap
import org.jetbrains.skia.Canvas as SkCanvas
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image as SkImage
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Paint as SkPaint
import org.jetbrains.skia.Rect as SkRect
import org.jetbrains.skia.SamplingMode

class Bitmap internal constructor(internal val skia: SkBitmap) {
    enum class CompressFormat { JPEG, PNG, WEBP, WEBP_LOSSY, WEBP_LOSSLESS }
    enum class Config { ALPHA_8, RGB_565, ARGB_8888 }

    val width: Int get() = skia.width
    val height: Int get() = skia.height
    val byteCount: Int get() = width * height * 4
    val config: Config get() = Config.ARGB_8888
    var isRecycled: Boolean = false
        private set

    internal fun image(): SkImage = SkImage.makeFromBitmap(skia)
    fun skiaBitmapForCompose(): SkBitmap = skia
    /** The pixels as B, G, R, A bytes, row after row (what the video writer takes). */
    fun bgraBytes(): ByteArray? = skia.readPixels(ImageInfo(width, height, org.jetbrains.skia.ColorType.BGRA_8888, ColorAlphaType.PREMUL), width * 4, 0, 0)

    /** [stream] is an OutputStream at the call sites. The bytes are written there; true = they were. */
    fun compress(format: CompressFormat, quality: Int, stream: Any?): Boolean {
        val f = when (format) {
            CompressFormat.JPEG -> EncodedImageFormat.JPEG
            CompressFormat.PNG -> EncodedImageFormat.PNG
            else -> EncodedImageFormat.WEBP
        }
        val bytes = image().encodeToData(f, quality)?.bytes ?: return false
        val out = stream as? OutputStream ?: return false
        out.write(bytes, 0, bytes.size)
        out.flush()
        return true
    }

    fun recycle() { isRecycled = true }
    fun getPixel(x: Int, y: Int): Int = skia.getColor(x, y)

    fun getPixels(pixels: IntArray, offset: Int, stride: Int, x: Int, y: Int, width: Int, height: Int) {
        for (row in 0 until height) for (col in 0 until width) {
            pixels[offset + row * stride + col] = skia.getColor(x + col, y + row)
        }
    }

    fun eraseColor(color: Int) { skia.erase(color) }

    fun copy(config: Config, isMutable: Boolean): Bitmap = createBitmap(this, 0, 0, width, height)

    companion object {
        private val SMOOTH = SamplingMode.CATMULL_ROM

        private fun blank(w: Int, h: Int): SkBitmap = SkBitmap().apply {
            allocPixels(ImageInfo.makeN32(w.coerceAtLeast(1), h.coerceAtLeast(1), ColorAlphaType.PREMUL))
            erase(0)
        }

        fun createBitmap(width: Int, height: Int, config: Config): Bitmap = Bitmap(blank(width, height))

        /** From ARGB ints, as on Android. */
        fun createBitmap(colors: IntArray, width: Int, height: Int, config: Config): Bitmap {
            val bytes = ByteArray(width * height * 4)
            for (i in 0 until width * height) {
                val c = colors[i]
                bytes[i * 4] = (c and 0xFF).toByte(); bytes[i * 4 + 1] = ((c shr 8) and 0xFF).toByte()
                bytes[i * 4 + 2] = ((c shr 16) and 0xFF).toByte(); bytes[i * 4 + 3] = ((c ushr 24) and 0xFF).toByte()
            }
            val src = SkBitmap()
            src.installPixels(ImageInfo(width, height, org.jetbrains.skia.ColorType.BGRA_8888, ColorAlphaType.UNPREMUL), bytes, width * 4)
            val out = blank(width, height)
            SkCanvas(out).drawImage(SkImage.makeFromBitmap(src), 0f, 0f)
            return Bitmap(out)
        }

        fun createBitmap(source: Bitmap, x: Int, y: Int, width: Int, height: Int): Bitmap {
            val out = blank(width, height)
            SkCanvas(out).drawImageRect(source.image(), SkRect.makeXYWH(x.toFloat(), y.toFloat(), width.toFloat(), height.toFloat()),
                SkRect.makeWH(width.toFloat(), height.toFloat()))
            return Bitmap(out)
        }

        /** The box the transformed source fills decides the new size, as on Android. */
        fun createBitmap(source: Bitmap, x: Int, y: Int, width: Int, height: Int, m: Matrix?, filter: Boolean): Bitmap {
            if (m == null) return createBitmap(source, x, y, width, height)
            val box = RectF(0f, 0f, width.toFloat(), height.toFloat()).also { m.mapRect(it) }
            val out = blank(kotlin.math.ceil(box.width()).toInt(), kotlin.math.ceil(box.height()).toInt())
            val c = SkCanvas(out)
            c.translate(-box.left, -box.top)
            c.concat(m.skia)
            c.drawImageRect(source.image(), SkRect.makeXYWH(x.toFloat(), y.toFloat(), width.toFloat(), height.toFloat()),
                SkRect.makeWH(width.toFloat(), height.toFloat()), SMOOTH, SkPaint(), true)
            return Bitmap(out)
        }

        fun createScaledBitmap(src: Bitmap, dstWidth: Int, dstHeight: Int, filter: Boolean): Bitmap {
            val out = blank(dstWidth, dstHeight)
            SkCanvas(out).drawImageRect(src.image(), SkRect.makeWH(src.width.toFloat(), src.height.toFloat()),
                SkRect.makeWH(dstWidth.toFloat(), dstHeight.toFloat()),
                if (filter) SMOOTH else SamplingMode.DEFAULT, SkPaint(), true)
            return Bitmap(out)
        }
    }
}

object BitmapFactory {
    class Options {
        var inJustDecodeBounds: Boolean = false
        var inSampleSize: Int = 1
        var inPreferredConfig: Bitmap.Config = Bitmap.Config.ARGB_8888
        var inMutable: Boolean = false
        var outWidth: Int = -1
        var outHeight: Int = -1
        var outMimeType: String? = null
    }

    private fun decode(bytes: ByteArray?, opts: Options?): Bitmap? {
        if (bytes == null || bytes.isEmpty()) return null
        val img = runCatching { SkImage.makeFromEncoded(bytes) }.getOrNull() ?: return null   // EXIF turns are applied by Skia
        opts?.outWidth = img.width
        opts?.outHeight = img.height
        if (opts?.inJustDecodeBounds == true) return null
        val full = runCatching { SkBitmap.makeFromImage(img) }.getOrNull() ?: return null
        val sample = (opts?.inSampleSize ?: 1).coerceAtLeast(1)
        val b = Bitmap(full)
        return if (sample > 1) Bitmap.createScaledBitmap(b, (b.width / sample).coerceAtLeast(1), (b.height / sample).coerceAtLeast(1), true) else b
    }

    fun decodeFile(pathName: String?, opts: Options? = null): Bitmap? =
        decode(pathName?.let { runCatching { jcompat.io.File(it).readBytes() }.getOrNull() }, opts)

    fun decodeStream(stream: InputStream?): Bitmap? = decode(stream?.readBytes(), null)
    fun decodeStream(stream: InputStream?, outPadding: Any?, opts: Options?): Bitmap? = decode(stream?.readBytes(), opts)

    fun decodeByteArray(data: ByteArray?, offset: Int, length: Int, opts: Options? = null): Bitmap? =
        decode(data?.copyOfRange(offset, offset + length), opts)

    fun decodeResource(res: Any?, id: Int, opts: Options? = null): Bitmap? =
        decode(com.ramachess.app.ResTable.drawablePath(id)?.let { com.ramachess.platform.platformReadResource(it) }, opts)
}
