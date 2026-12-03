package com.ramachess.app.ui.theme

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import jcompat.io.File
import jcompat.coroutines.IO
import jcompat.lang.synchronized

/**
 * The page background on EVERY screen (owner, oct26, like Chess.com): "default" (as before), "pink", "royal"
 * (Royal Night, deep blue-violet) or "photo" (the player's own picture, dimmed so text stays readable).
 * Free, Pro and Max may all change it; the server switch "bg_themes_premium" can make the themes paid later.
 */
object AppBackground {
    private const val PREFS = "ramachess_background"
    private const val PREFS_SAVE_DELAY_MS = 250L
    private var app: Context? = null

    var style by mutableStateOf("default"); private set
    /** 0..0.9: how much the photo is dimmed under the pages. */
    var dim by mutableFloatStateOf(0.55f); private set
    /** Bumped when a new photo is saved, so the picture reloads. */
    var photoRev by mutableIntStateOf(0); private set
    /** A photo was saved earlier. Known from init (off the main thread), so the screen need not ask the disk while drawing. */
    var hasPhoto by mutableStateOf(false); private set

    // Its own scope: leaving the screen while a photo is being saved must not lose the photo.
    private val scope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }
    private var prefsJob: Job? = null

    fun init(context: Context) {
        app = context.applicationContext
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        style = p.getString("style", "default") ?: "default"
        dim = p.getFloat("dim", 0.55f)
        hasPhoto = photoFile()?.exists() == true
        if (style == "photo" && !hasPhoto) style = "default"
    }

    fun photoFile(): File? = app?.let { File(it.filesDir, "app_background.jpg") }

    fun choose(s: String) {
        style = s
        savePrefs()
    }

    fun changeDim(d: Float) {
        dim = d.coerceIn(0f, 0.9f)
        savePrefs()
    }

    /**
     * Saved on an IO thread with commit(), a moment after the last change. apply() here wrote once per slider step and
     * left a disk write that the MAIN thread must finish when the Activity pauses (the FileDescriptor.sync ANR in Play Vitals).
     */
    @SuppressLint("ApplySharedPref")
    private fun savePrefs() {
        val ctx = app ?: return
        val s = style
        val d = dim
        prefsJob?.cancel()
        prefsJob = scope.launch(Dispatchers.IO) {
            delay(PREFS_SAVE_DELAY_MS)
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("style", s).putFloat("dim", d).commit()
        }
    }

    /**
     * Copies the picked picture into the app off the main thread, then switches to it. A big photo took seconds to decode and
     * write, and this ran on the main thread. [onFailed] (main thread) = could not read it. Nothing on screen changes until it is ready.
     */
    fun savePhoto(context: Context, uri: Uri, onFailed: () -> Unit) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) { writePhoto(context, uri) }
            if (ok) {
                hasPhoto = true
                photoRev++
                choose("photo")
            } else onFailed()
        }
    }

    /** IO thread. JPEG, long side at most the screen's and never over 1600 px. Goes through a temp file: the photo on show is never half written. */
    private fun writePhoto(context: Context, uri: Uri): Boolean = runCatching { synchronized(this) {   // iOS port: was @Synchronized (JVM only); the same lock, taken by hand
        val f = photoFile() ?: return false
        val screen = Resources.getSystem().displayMetrics
        val maxSide = minOf(1600, maxOf(screen.widthPixels, screen.heightPixels)).coerceAtLeast(1)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        // The largest sampling that still leaves at least maxSide pixels, then an exact scale down: sharp, and no more memory than needed.
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return false
        // A camera photo often stores its turn only as EXIF, which neither the decoder nor the saved JPEG keeps.
        val turn = runCatching {
            context.contentResolver.openInputStream(uri)?.use {
                when (android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL)) {
                    android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            }
        }.getOrNull() ?: 0f
        val longest = maxOf(decoded.width, decoded.height)
        val scaled = if (longest > maxSide) Bitmap.createScaledBitmap(
            decoded,
            (decoded.width * maxSide / longest).coerceAtLeast(1),
            (decoded.height * maxSide / longest).coerceAtLeast(1),
            true,
        ) else decoded
        if (scaled !== decoded) decoded.recycle()
        val bmp = if (turn != 0f) Bitmap.createBitmap(scaled, 0, 0, scaled.width, scaled.height, android.graphics.Matrix().apply { postRotate(turn) }, true)
            .also { if (it !== scaled) scaled.recycle() } else scaled
        val tmp = File(f.parentFile, "${f.name}.tmp")
        val written = tmp.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        bmp.recycle()
        if (!written || !tmp.renameTo(f)) {
            tmp.delete()
            return false
        }
        true
    } }.getOrDefault(false)

    /** The page colour for the chosen theme (photo = see-through, the picture is drawn under the app). */
    fun page(dark: Boolean, base: Color): Color = when (style) {
        "pink" -> if (dark) Color(0xFF241018) else Color(0xFFFCE7F1)
        "royal" -> if (dark) Color(0xFF0F1230) else Color(0xFFE9ECFF)
        "photo" -> Color.Transparent
        else -> base
    }
}
