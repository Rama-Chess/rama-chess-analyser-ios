// Look-alikes of android.app.Activity / ActivityManager / Application.
package android.app

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.view.Window
import android.view.WindowManager
import com.google.android.gms.tasks.MainPoster
import com.ramachess.platform.platformTotalMemoryBytes

/** There is one screen host and it never rotates-and-restarts, finishes or changes window flags. */
open class Activity : ContextWrapper(null) {
    var requestedOrientation: Int = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    val window: Window = Window()
    val windowManager: WindowManager get() = WindowManager.instance
    val isChangingConfigurations: Boolean get() = false
    val isFinishing: Boolean get() = false
    val isDestroyed: Boolean get() = false
    var intent: Intent? = null

    fun finish() {}
    fun finishAffinity() {}
    fun moveTaskToBack(nonRoot: Boolean): Boolean = false
    fun recreate() {}
    fun runOnUiThread(action: () -> Unit) = MainPoster.post(action)
    fun setShowWhenLocked(show: Boolean) {}
    fun setTurnScreenOn(on: Boolean) {}
}

open class Application : ContextWrapper(null)

class ActivityManager private constructor() {
    class MemoryInfo {
        var availMem: Long = 0L
        var totalMem: Long = 0L
        var threshold: Long = 0L
        var lowMemory: Boolean = false
    }

    fun getMemoryInfo(outInfo: MemoryInfo) {
        val total = platformTotalMemoryBytes()
        outInfo.totalMem = total
        // Free memory cannot be asked for portably; half of the total is a cautious figure.
        outInfo.availMem = total / 2
        outInfo.threshold = 0L
        outInfo.lowMemory = false
    }

    val isLowRamDevice: Boolean get() = false
    val memoryClass: Int get() = 256
    val largeMemoryClass: Int get() = 512

    companion object {
        internal val instance = ActivityManager()
    }
}
