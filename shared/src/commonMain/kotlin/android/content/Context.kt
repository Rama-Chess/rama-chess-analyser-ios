// Look-alike of android.content.Context: only the parts the Rama Chess code calls.
package android.content

import android.app.ActivityManager
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.AssetManager
import android.content.res.Resources
import android.net.ConnectivityManager
import android.view.WindowManager
import jcompat.io.File
import com.ramachess.platform.platformAppDirPath
import com.ramachess.platform.platformOpenUrl
import com.ramachess.platform.platformShareText

/** Thrown by startActivity when nothing here can handle the Intent (as Android does). */
class ActivityNotFoundException(message: String) : RuntimeException(message)

open class Context {
    open val applicationContext: Context get() = AppContext
    open val packageName: String get() = "com.ramachess.app"

    val filesDir: File get() = File(platformAppDirPath("files"))
    val cacheDir: File get() = File(platformAppDirPath("cache"))
    fun getExternalFilesDir(type: String?): File? = File(platformAppDirPath("files"))

    val assets: AssetManager get() = AssetManager
    val resources: Resources get() = Resources
    val packageManager: PackageManager get() = PackageManager.instance
    val applicationInfo: ApplicationInfo get() = ApplicationInfo.instance
    val contentResolver: ContentResolver get() = ContentResolver.instance

    open fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
        prefs.getOrPut(name) { StoredPreferences(name) }

    /** The few system services the app asks for. Unknown names give null, as on Android. */
    fun getSystemService(name: String): Any? = when (name) {
        CLIPBOARD_SERVICE -> ClipboardManager.instance
        ACTIVITY_SERVICE -> ActivityManager.instance
        CONNECTIVITY_SERVICE -> ConnectivityManager.instance
        WINDOW_SERVICE -> WindowManager.instance
        NOTIFICATION_SERVICE -> android.app.NotificationManager.instance
        else -> null
    }

    /**
     * Web links (ACTION_VIEW on http/https with no package named) open in the browser, share
     * intents go to the share sheet. Anything else throws [ActivityNotFoundException], the way
     * Android does when no app can take the Intent.
     */
    open fun startActivity(intent: Intent) {
        val target = intent.chooserTarget ?: intent
        val url = target.data?.toString()
        when {
            target.action == Intent.ACTION_VIEW && url != null && target.`package` == null &&
                (url.startsWith("http://") || url.startsWith("https://")) ->
                if (!platformOpenUrl(url)) throw ActivityNotFoundException("no browser for $url")

            target.action == Intent.ACTION_SEND -> {
                val text = target.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
                val file = target.getUriExtra(Intent.EXTRA_STREAM)?.toString()?.removePrefix("file://")
                if (file != null) {
                    if (!com.ramachess.platform.platformShareFile(file, text.ifBlank { null }, target.getStringExtra(Intent.EXTRA_SUBJECT)))
                        throw ActivityNotFoundException("nothing to share with")
                } else if (!platformShareText(text, target.getStringExtra(Intent.EXTRA_SUBJECT)))
                    throw ActivityNotFoundException("nothing to share with")
            }

            else -> throw ActivityNotFoundException("No Activity found to handle $target")
        }
    }

    companion object {
        const val MODE_PRIVATE = 0
        const val CLIPBOARD_SERVICE = "clipboard"
        const val ACTIVITY_SERVICE = "activity"
        const val CONNECTIVITY_SERVICE = "connectivity"
        const val WINDOW_SERVICE = "window"
        const val NOTIFICATION_SERVICE = "notification"
        const val AUDIO_SERVICE = "audio"
        const val VIBRATOR_SERVICE = "vibrator"
        const val INPUT_METHOD_SERVICE = "input_method"

        private val prefs = HashMap<String, SharedPreferences>()
    }
}

open class ContextWrapper(base: Context?) : Context() {
    /** Non-null as on Android; with no wrapped context it is the app context. */
    open val baseContext: Context get() = wrapped ?: AppContext
    private val wrapped: Context? = base
}

/**
 * The one app-wide context. There are no activities here, so every Context is this one; it is an
 * Activity so that the app's `context as? Activity` checks succeed.
 */
object AppContext : android.app.Activity()

class ClipData private constructor(val label: CharSequence?, val text: CharSequence?) {
    companion object {
        fun newRawUri(label: CharSequence?, uri: android.net.Uri?): ClipData = newPlainText(label, uri?.toString())
        fun newPlainText(label: CharSequence?, text: CharSequence?): ClipData = ClipData(label, text)
    }
}

class ClipboardManager private constructor() {
    private var clip: ClipData? = null

    fun setPrimaryClip(clip: ClipData) {
        this.clip = clip
        com.ramachess.platform.platformSetClipboardText(clip.text?.toString().orEmpty())
    }

    val primaryClip: ClipData? get() = clip
    fun hasPrimaryClip(): Boolean = clip != null

    companion object {
        internal val instance = ClipboardManager()
    }
}

/** Nothing can be opened through content:// links here. */
class ContentResolver private constructor() {
    /** A file:// Uri (what the pickers give) is read from disk; nothing else can be opened here. */
    fun openInputStream(uri: android.net.Uri): jcompat.io.InputStream? =
        uri.toString().takeIf { it.startsWith("file://") }?.let { runCatching { jcompat.io.FileInputStream(jcompat.io.File(it.removePrefix("file://"))) }.getOrNull() }
    fun openOutputStream(uri: android.net.Uri): jcompat.io.OutputStream? =
        uri.toString().takeIf { it.startsWith("file://") }?.let { jcompat.io.FileOutputStream(jcompat.io.File(it.removePrefix("file://"))) }
    /** A picked file's type from its extension (what the pickers give). */
    fun getType(uri: android.net.Uri): String? {
        val ext = uri.toString().substringAfterLast('.', "").lowercase()
        return when (ext) {
            "mp3" -> "audio/mpeg"; "m4a", "aac", "mp4a" -> "audio/mp4"; "wav" -> "audio/wav"; "ogg", "oga" -> "application/ogg"
            "flac" -> "audio/flac"; "opus" -> "audio/opus"; "caf" -> "audio/x-caf"
            "jpg", "jpeg" -> "image/jpeg"; "png" -> "image/png"; "gif" -> "image/gif"; "webp" -> "image/webp"; "heic" -> "image/heic"
            "mp4", "mov" -> "video/mp4"; "pgn" -> "application/x-chess-pgn"; "txt" -> "text/plain"
            else -> null
        }
    }

    /** OpenableColumns of a file:// Uri: its name and size. */
    fun query(uri: android.net.Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?): android.database.Cursor? {
        val path = uri.toString().takeIf { it.startsWith("file://") }?.removePrefix("file://") ?: return null
        val f = jcompat.io.File(path)
        val cols = projection ?: arrayOf(android.provider.OpenableColumns.DISPLAY_NAME, android.provider.OpenableColumns.SIZE)
        return android.database.Cursor(cols.map { c ->
            when (c) { android.provider.OpenableColumns.DISPLAY_NAME -> f.name; android.provider.OpenableColumns.SIZE -> f.length(); else -> null }
        })
    }

    companion object {
        internal val instance = ContentResolver()
    }
}
