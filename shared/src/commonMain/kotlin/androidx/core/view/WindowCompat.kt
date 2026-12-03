// Look-alikes of androidx.core.view.WindowCompat / WindowInsetsControllerCompat. No-ops: the
// status bar look on iOS is set by the app's Info.plist / view controller, not from here.
package androidx.core.view

import android.view.View
import android.view.Window

class WindowInsetsControllerCompat internal constructor() {
    var isAppearanceLightStatusBars: Boolean = false
    var isAppearanceLightNavigationBars: Boolean = false
    var systemBarsBehavior: Int = 0

    fun hide(types: Int) {}
    fun show(types: Int) {}

    companion object {
        const val BEHAVIOR_DEFAULT = 1
        const val BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE = 2
    }
}

object WindowInsetsCompat {
    object Type {
        fun statusBars(): Int = 1
        fun navigationBars(): Int = 2
        fun systemBars(): Int = 7
        fun ime(): Int = 8
    }
}

object WindowCompat {
    fun getInsetsController(window: Window, view: View): WindowInsetsControllerCompat = WindowInsetsControllerCompat()
    fun setDecorFitsSystemWindows(window: Window, decorFitsSystemWindows: Boolean) {}
}
