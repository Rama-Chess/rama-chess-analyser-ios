// LocalContext and LocalConfiguration exist only in Android's Compose. These stand in for them
// under the same names so the screens compile unchanged; PlatformRoot provides the values.
package androidx.compose.ui.platform

import android.content.AppContext
import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf

val LocalContext = staticCompositionLocalOf<Context> { AppContext }

class Configuration(
    val screenWidthDp: Int = 360,
    val screenHeightDp: Int = 780,
    val fontScale: Float = 1f,
) {
    val smallestScreenWidthDp: Int get() = minOf(screenWidthDp, screenHeightDp)
    val orientation: Int
        get() = if (screenWidthDp > screenHeightDp) ORIENTATION_LANDSCAPE else ORIENTATION_PORTRAIT

    companion object {
        const val ORIENTATION_PORTRAIT = 1
        const val ORIENTATION_LANDSCAPE = 2
    }
}

val LocalConfiguration = staticCompositionLocalOf { Configuration() }

/** There is no Android View under the Compose tree here; this one accepts the calls and does nothing. */
val LocalView = staticCompositionLocalOf<android.view.View> { android.view.View.root }
