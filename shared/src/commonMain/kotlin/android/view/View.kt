// Look-alikes of the few android.view classes the Compose screens reach through LocalView.
// They hold no real view: haptics, window flags and insets calls are accepted and do nothing.
package android.view

import android.content.AppContext
import android.content.Context
import android.content.res.Resources
import android.util.DisplayMetrics

class Display internal constructor() {
    val rotation: Int get() = 0
    val refreshRate: Float get() = 60f

    fun getMetrics(outMetrics: DisplayMetrics) {}
    fun getRealMetrics(outMetrics: DisplayMetrics) {}
}

/** android.graphics.Rect as WindowMetrics.bounds uses it. */
class Bounds internal constructor(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    fun width(): Int = right - left
    fun height(): Int = bottom - top
}

class WindowMetrics internal constructor() {
    val bounds: Bounds get() = Bounds(0, 0, 0, 0)
}

class WindowManager private constructor() {
    val defaultDisplay: Display get() = Display()
    val currentWindowMetrics: WindowMetrics get() = WindowMetrics()
    val maximumWindowMetrics: WindowMetrics get() = WindowMetrics()

    class LayoutParams {
        var flags: Int = 0
        var dimAmount: Float = 0f
        var width: Int = 0
        var height: Int = 0
        var screenBrightness: Float = -1f
        var softInputMode: Int = 0
        var layoutInDisplayCutoutMode: Int = 0

        companion object {
            const val FLAG_KEEP_SCREEN_ON = 0x00000080
            const val FLAG_DIM_BEHIND = 0x00000002
            const val FLAG_FULLSCREEN = 0x00000400
            const val FLAG_LAYOUT_NO_LIMITS = 0x00000200
            const val FLAG_SECURE = 0x00002000
            const val FLAG_NOT_FOCUSABLE = 0x00000008
            const val FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS = -0x80000000
            const val FLAG_TRANSLUCENT_STATUS = 0x04000000
            const val FLAG_TRANSLUCENT_NAVIGATION = 0x08000000
            const val MATCH_PARENT = -1
            const val WRAP_CONTENT = -2
            const val SOFT_INPUT_ADJUST_RESIZE = 0x10
            const val SOFT_INPUT_ADJUST_NOTHING = 0x30
            const val LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES = 1
            const val LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS = 3
        }
    }

    companion object {
        internal val instance = WindowManager()
    }
}

class Window internal constructor() {
    var statusBarColor: Int = 0
    var navigationBarColor: Int = 0
    var isNavigationBarContrastEnforced: Boolean = false
    var isStatusBarContrastEnforced: Boolean = false
    val attributes: WindowManager.LayoutParams = WindowManager.LayoutParams()
    val decorView: View get() = View.root

    fun addFlags(flags: Int) {}
    fun clearFlags(flags: Int) {}
    fun setFlags(flags: Int, mask: Int) {}
    fun setDimAmount(amount: Float) {}
    fun setLayout(width: Int, height: Int) {}
    fun setSoftInputMode(mode: Int) {}
    fun setBackgroundDrawable(drawable: Any?) {}
    fun setWindowAnimations(resId: Int) {}
    fun setGravity(gravity: Int) {}
}

interface ViewParent {
    val parent: ViewParent?
}

open class View internal constructor() : ViewParent {
    val context: Context get() = AppContext
    val resources: Resources get() = Resources
    override val parent: ViewParent? get() = null
    val rootView: View get() = root
    var keepScreenOn: Boolean = false
    var isHapticFeedbackEnabled: Boolean = true
    val width: Int get() = 0
    val height: Int get() = 0
    val isInEditMode: Boolean get() = false
    val display: Display? get() = null
    val windowToken: Any? get() = null
    var systemUiVisibility: Int = 0

    fun performHapticFeedback(feedbackConstant: Int): Boolean = false
    fun performHapticFeedback(feedbackConstant: Int, flags: Int): Boolean = false
    fun playSoundEffect(soundConstant: Int) {}
    fun post(action: () -> Unit): Boolean {
        com.google.android.gms.tasks.MainPoster.post(action)
        return true
    }
    fun postDelayed(action: () -> Unit, delayMillis: Long): Boolean = android.os.Handler().postDelayed({ action() }, delayMillis)
    /** There is no Android window to measure against: reports the top-left corner. */
    fun getLocationOnScreen(outLocation: IntArray) {
        outLocation[0] = 0
        outLocation[1] = 0
    }

    fun getLocationInWindow(outLocation: IntArray) {
        outLocation[0] = 0
        outLocation[1] = 0
    }

    fun invalidate() {}
    fun requestLayout() {}

    companion object {
        const val VISIBLE = 0
        const val INVISIBLE = 4
        const val GONE = 8
        internal val root = View()
    }
}

open class ViewGroup internal constructor() : View()

object HapticFeedbackConstants {
    const val LONG_PRESS = 0
    const val VIRTUAL_KEY = 1
    const val KEYBOARD_TAP = 3
    const val CLOCK_TICK = 4
    const val CONTEXT_CLICK = 6
    const val CONFIRM = 16
    const val REJECT = 17
    const val GESTURE_START = 12
    const val GESTURE_END = 13
    const val FLAG_IGNORE_VIEW_SETTING = 1
    const val FLAG_IGNORE_GLOBAL_SETTING = 2
}

object Gravity {
    const val CENTER = 17
    const val CENTER_VERTICAL = 16
    const val CENTER_HORIZONTAL = 1
    const val TOP = 48
    const val BOTTOM = 80
    const val START = 8388611
    const val END = 8388613
}
