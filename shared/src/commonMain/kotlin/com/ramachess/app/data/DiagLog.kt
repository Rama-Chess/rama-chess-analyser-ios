package com.ramachess.app.data

import android.content.Context
import jcompat.io.File
import jcompat.lang.System
import kotlin.concurrent.Volatile
import jcompat.lang.Thread
import jcompat.concurrent.thread

/**
 * Tiny on-device diagnostic log for problems we can't see over logcat (USB debugging is dead on the
 * test Vivo). Appends timestamped lines to Android/data/<pkg>/files/diag.txt, retrievable over MTP.
 *
 * Deliberately dependency-free and crash-proof: a diagnostic must never take the app down. Trimmed to
 * a bounded size so it can't grow without limit.
 */
object DiagLog {
    @Volatile private var appCtx: Context? = null
    private const val MAX_BYTES = 200_000L

    fun init(context: Context) { appCtx = context.applicationContext }

    fun log(tag: String, msg: String) {
        // Mirror to logcat so it's visible live over `adb logcat -s RamaDiag` while debugging.
        try { android.util.Log.i("RamaDiag", "[$tag] $msg") } catch (_: Throwable) {}
        val ctx = appCtx ?: return
        val line = "${System.currentTimeMillis()} [$tag] $msg\n"
        // File I/O on ONE background thread (keeps the order): callers include the main thread, every ~2 s.
        try {
            writer.execute {
                try {
                    val f = File(ctx.getExternalFilesDir(null), "diag.txt")
                    if (f.exists() && f.length() > MAX_BYTES) f.delete()
                    f.appendText(line)
                } catch (_: Throwable) { /* never crash for a log line */ }
            }
        } catch (_: Throwable) { /* never crash for a log line */ }
    }

    private val writer = jcompat.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "DiagLog").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }
    }
}
