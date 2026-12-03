// The Android app uses Coil 2 (package coil.*). Coil 3 (package coil3.*) is the multiplatform
// one. These are thin Coil-2-shaped fronts over Coil 3, so the app's image calls stay unchanged.
//
// Two things are translated on the way through (see [toCoil3Data]):
//   "file:///android_asset/<path>"  -> the bundled copy in composeResources/files/<path>
//   an R.drawable / R.mipmap id     -> the bundled copy in composeResources/drawable/
// Both are read by [BundledFetcher] straight from the app bundle, on Coil's background thread.
//
package coil

import android.content.Context
import coil.request.ImageRequest
import coil3.PlatformContext
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.key.Keyer
import coil3.request.Options
import coil3.serviceLoaderEnabled
import coil3.svg.SvgDecoder
import com.ramachess.app.ResTable
import com.ramachess.platform.platformReadResource
import okio.Buffer
import jcompat.coroutines.IO
import okio.Path.Companion.toPath

/** A file inside composeResources/, e.g. "files/pieces/cburnett/wK.svg". */
data class BundledImage(val path: String)

private class BundledFetcher(private val data: BundledImage, private val options: Options) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val bytes = platformReadResource(data.path) ?: throw IllegalStateException("not in the bundle: ${data.path}")
        return SourceFetchResult(
            source = ImageSource(Buffer().apply { write(bytes) }, options.fileSystem),
            mimeType = null,
            dataSource = DataSource.DISK,
        )
    }

    class Factory : Fetcher.Factory<BundledImage> {
        override fun create(data: BundledImage, options: Options, imageLoader: coil3.ImageLoader): Fetcher =
            BundledFetcher(data, options)
    }
}

private class BundledKeyer : Keyer<BundledImage> {
    override fun key(data: BundledImage, options: Options): String = "bundled:" + data.path
}

/** The one image loader of the app (what RamaChessApp.newImageLoader() built on Android). */
val RamaImageLoader: coil3.ImageLoader by lazy {
    coil3.ImageLoader.Builder(PlatformContext.INSTANCE)
        .serviceLoaderEnabled(false)
        .components {
            add(BundledFetcher.Factory())
            add(BundledKeyer())
            add(SvgDecoder.Factory())
            add(coil3.network.ktor3.KtorNetworkFetcherFactory())   // web pictures
        }
        .build()
}

private const val ASSET_PREFIX = "file:///android_asset/"

/** Turns the model the Android code hands to Coil into something Coil 3 can load here. */
fun toCoil3Data(data: Any?): Any? = when (data) {
    is String -> if (data.startsWith(ASSET_PREFIX)) BundledImage("files/" + data.removePrefix(ASSET_PREFIX)) else data
    is Int -> ResTable.drawablePath(data)?.let { BundledImage(it) }
    is android.net.Uri -> toCoil3Data(data.toString())
    // A picture file on disk (the jcompat look-alike of java.io.File): Coil 3 loads an okio Path.
    is jcompat.io.File -> data.path.toPath()
    else -> data
}

/** Model as the composables get it: either a look-alike ImageRequest or raw data. */
internal fun toCoil3Model(model: Any?): Any? = when (model) {
    is ImageRequest -> model.coil3
    else -> toCoil3Data(model)
}

/** Coil 2's `Coil.imageLoader(context)` / `context.imageLoader`. */
class ImageLoader internal constructor(val coil3: coil3.ImageLoader) {
    fun enqueue(request: ImageRequest) {
        coil3.enqueue(request.coil3)
    }

    /** Coil 2's execute: the picture as a bitmap, for the share cards. A failed load gives a null drawable. */
    suspend fun execute(request: ImageRequest): ImageResult = ImageResult(
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { loadBitmap(request) }.getOrNull()?.let { android.graphics.drawable.BitmapDrawable(it) }
        })

    private fun bytesOf(data: Any?): ByteArray? = when (val d = toCoil3Data(data)) {
        is BundledImage -> platformReadResource(d.path)
        is okio.Path -> jcompat.io.File(d.toString()).readBytes()
        is String -> when {
            d.startsWith("http://") || d.startsWith("https://") ->
                (jcompat.net.URL(d).openConnection() as jcompat.net.HttpURLConnection).run {
                    connectTimeout = 8000; readTimeout = 10000
                    inputStream.use { it.readBytes() }
                }
            else -> jcompat.io.File(d.removePrefix("file://")).readBytes()
        }
        else -> null
    }

    private fun loadBitmap(r: ImageRequest): android.graphics.Bitmap? {
        val bytes = bytesOf(r.rawData) ?: return null
        val head = bytes.copyOfRange(0, minOf(bytes.size, 256)).decodeToString()
        val bmp = if (head.contains("<svg") || head.startsWith("<?xml")) renderSvg(bytes, r.widthPx ?: 256, r.heightPx ?: r.widthPx ?: 256)
        else android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val w = r.widthPx; val h = r.heightPx
        return if (w != null && h != null && (bmp.width > w || bmp.height > h)) {
            val k = minOf(w.toFloat() / bmp.width, h.toFloat() / bmp.height)
            android.graphics.Bitmap.createScaledBitmap(bmp, (bmp.width * k).toInt().coerceAtLeast(1), (bmp.height * k).toInt().coerceAtLeast(1), true)
        } else bmp
    }

    private fun renderSvg(bytes: ByteArray, w: Int, h: Int): android.graphics.Bitmap = renderSvgBitmap(bytes, w, h)
}

/** An SVG drawn into a [w] x [h] bitmap (Skia's SVG DOM). Also used by the move-feedback badges in videos / share cards. */
internal fun renderSvgBitmap(bytes: ByteArray, w: Int, h: Int): android.graphics.Bitmap {
        val out = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val dom = org.jetbrains.skia.svg.SVGDOM(org.jetbrains.skia.Data.makeFromBytes(bytes))
        dom.setContainerSize(w.toFloat(), h.toFloat())
        dom.root?.let { root ->
            val vb = root.viewBox
            if (vb != null) {
                root.width = org.jetbrains.skia.svg.SVGLength(w.toFloat())
                root.height = org.jetbrains.skia.svg.SVGLength(h.toFloat())
            }
        }
        dom.render(org.jetbrains.skia.Canvas(out.skiaBitmapForCompose()))
        return out
}

class ImageResult(val drawable: android.graphics.drawable.Drawable?)

/** Coil 2's `context.imageLoader`. */
val Context.imageLoader: ImageLoader get() = Coil.imageLoader(this)

object Coil {
    fun imageLoader(context: Context): ImageLoader = ImageLoader(RamaImageLoader)
}
