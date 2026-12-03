// Look-alike of android.content.res.AssetManager. The Android app's assets were copied into
// composeResources/files/ (same folder structure); they are read through platformReadAsset.
// composeResources cannot be listed at run time, so list() uses files/_index.txt, a list of every
// asset path that is written when the assets are copied in.
package android.content.res

import jcompat.io.IOException
import jcompat.io.InputStream
import com.ramachess.platform.platformReadAsset
import android.util.DisplayMetrics
import jcompat.io.ByteArrayInputStream

/** What openFd gives. There are no file descriptors here: the asset's bytes are carried instead. */
class AssetFileDescriptor internal constructor(val path: String, val bytes: ByteArray) : AutoCloseable {
    val fileDescriptor: AssetFileDescriptor get() = this
    val startOffset: Long get() = 0L
    val length: Long get() = bytes.size.toLong()
    val declaredLength: Long get() = bytes.size.toLong()
    override fun close() {}
}

object AssetManager {
    private val index: List<String> by lazy {
        platformReadAsset("_index.txt")?.decodeToString()
            ?.split('\n')?.map { it.trim() }?.filter { it.isNotEmpty() }
            ?: emptyList()
    }

    /** Throws an IOException when the asset does not exist, as Android does. */
    fun open(fileName: String): InputStream {
        val bytes = platformReadAsset(fileName) ?: throw IOException("asset not found: $fileName")
        return ByteArrayInputStream(bytes)
    }

    fun openFd(fileName: String): AssetFileDescriptor {
        val bytes = platformReadAsset(fileName) ?: throw IOException("asset not found: $fileName")
        return AssetFileDescriptor(fileName, bytes)
    }

    /** The names (files and folders) directly inside [path]; empty when there are none. */
    fun list(path: String): Array<String>? {
        val prefix = path.trim('/').let { if (it.isEmpty()) "" else "$it/" }
        val names = LinkedHashSet<String>()
        for (p in index) {
            if (!p.startsWith(prefix)) continue
            val rest = p.substring(prefix.length)
            if (rest.isEmpty() || rest == "_index.txt") continue
            names.add(rest.substringBefore('/'))
        }
        return names.toTypedArray()
    }

    /** Asset bytes, or null when missing: for stand-ins that want no exception. */
    fun readBytesOrNull(fileName: String): ByteArray? = platformReadAsset(fileName)
}

class LocaleList { fun get(index: Int): jcompat.util.Locale? = jcompat.util.Locale("en") }

class Configuration {
    var orientation: Int = ORIENTATION_PORTRAIT
    var screenWidthDp: Int = 360
    var screenHeightDp: Int = 780
    var fontScale: Float = 1f
    var uiMode: Int = 0
    val locales: LocaleList = LocaleList()

    companion object {
        const val ORIENTATION_PORTRAIT = 1
        const val ORIENTATION_LANDSCAPE = 2
        const val UI_MODE_NIGHT_MASK = 0x30
        const val UI_MODE_NIGHT_YES = 0x20
    }
}

object Resources {
    val displayMetrics: DisplayMetrics = DisplayMetrics()
    val configuration: Configuration = Configuration()
    fun getSystem(): Resources = this
}
