// Coil 2's ImageRequest, as a front over Coil 3's. See coil/CoilLookAlike.kt.
package coil.request

import android.content.Context
import coil.toCoil3Data
import coil3.PlatformContext
import coil3.request.crossfade

class ImageRequest internal constructor(val coil3: coil3.request.ImageRequest, internal val rawData: Any? = null, internal val widthPx: Int? = null, internal val heightPx: Int? = null) {
    val data: Any get() = coil3.data

    class Builder(context: Context) {
        private val b = coil3.request.ImageRequest.Builder(PlatformContext.INSTANCE)
        private var raw: Any? = null
        private var w: Int? = null
        private var h: Int? = null

        fun data(data: Any?): Builder = apply { raw = data; b.data(toCoil3Data(data)) }
        fun crossfade(enable: Boolean): Builder = apply { b.crossfade(enable) }
        fun crossfade(durationMillis: Int): Builder = apply { b.crossfade(durationMillis) }
        fun size(size: Int): Builder = apply { w = size; h = size; b.size(size) }
        fun size(width: Int, height: Int): Builder = apply { w = width; h = height; b.size(width, height) }
        fun memoryCacheKey(key: String?): Builder = apply { b.memoryCacheKey(key) }
        fun diskCacheKey(key: String?): Builder = apply { b.diskCacheKey(key) }

        /** The SVG decoder is always installed in the app's loader, so this has nothing to add. */
        fun decoderFactory(factory: Any?): Builder = this

        /** Hardware bitmaps are an Android matter. */
        fun allowHardware(enable: Boolean): Builder = this

        fun build(): ImageRequest = ImageRequest(b.build(), raw, w, h)
    }
}
