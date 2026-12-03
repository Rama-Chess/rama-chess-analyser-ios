// Look-alike of android.widget.Toast. show() hands the text to ToastHost, which the app root draws.
package android.widget

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class Toast private constructor(private val text: String, private val duration: Int) {
    fun show() {
        ToastHost.serial++
        ToastHost.durationMs = if (duration == LENGTH_LONG) 3500L else 2000L
        ToastHost.text = text
    }

    fun cancel() {
        if (ToastHost.text == text) ToastHost.text = null
    }

    companion object {
        const val LENGTH_SHORT = 0
        const val LENGTH_LONG = 1

        fun makeText(context: Context?, text: CharSequence?, duration: Int): Toast =
            Toast(text?.toString().orEmpty(), duration)
    }
}

object ToastHost {
    var text by mutableStateOf<String?>(null)
    var serial by mutableStateOf(0)
    var durationMs = 2000L
}
