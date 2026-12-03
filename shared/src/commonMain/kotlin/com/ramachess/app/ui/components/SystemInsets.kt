package com.ramachess.app.ui.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView

/**
 * The status-bar inset, measured on the **Activity's** window so a floating window can borrow it.
 *
 * A Compose `Dialog` can't be trusted to report its own insets. From API 31 up, `AndroidDialog`
 * always applies `DialogWindowTheme`, which — unlike the `FloatingDialogWindowTheme` it uses on
 * API <= 30 — never clears `android:windowIsFloating`, and a floating window gets no insets
 * dispatched to it, so `WindowInsets.statusBars` inside one reads 0. The Activity's window is
 * `enableEdgeToEdge()` + `adjustResize` and reports the real numbers, so we measure there once and
 * let the dialogs read the value.
 *
 * The chat used to be the caller. It isn't any more — it stopped being a Dialog (see
 * [ChatSurface]) and now reads the Activity's insets directly, like any other screen. What is left
 * is [PhotoViewerDialog], which is genuinely a dialog and genuinely needs a status-bar inset for
 * its close button.
 */
object SystemInsets {
    /** Status-bar height in px — a floating dialog's own window reports it as 0. */
    var statusTopPx by mutableIntStateOf(0)
        internal set
    /** Navigation-bar (gesture bar / three buttons) height in px, measured the same way. */
    var navBottomPx by mutableIntStateOf(0)
        internal set
}

/**
 * Publishes the Activity window's insets into [SystemInsets]. Mounted once, high in the Activity's
 * own composition — never inside a dialog, whose numbers are the ones we're working around.
 *
 * Reading the inset here is what subscribes this composable to it, so it recomposes (and only it —
 * keep it a leaf) whenever the status bar's height changes.
 */
@Composable
fun SystemInsetsProbe() {
    val density = LocalDensity.current
    val top = WindowInsets.statusBars.getTop(density)
    val bottom = WindowInsets.navigationBars.getBottom(density)
    SideEffect { SystemInsets.statusTopPx = top; SystemInsets.navBottomPx = bottom }
}

/**
 * The bottom twin of [chatHeaderInsets], for a full-screen pop-up with a button pinned at the bottom
 * (owner, oct02: "Done is cropped" on the Analyser's engine settings). The dialog window reports no
 * insets, and on some devices it is as tall as the whole display, so its last row sat under the
 * navigation bar or below the edge of the screen. Measure where the window really ends on screen and
 * pad by whatever part of it is lower than the top of the navigation bar.
 */
@Composable
fun Modifier.dialogBottomInsets(): Modifier {
    val density = LocalDensity.current
    val navBottom = maxOf(WindowInsets.navigationBars.getBottom(density), SystemInsets.navBottomPx)
    val view = LocalView.current
    var overshoot by remember { mutableIntStateOf(0) }
    return this
        .onGloballyPositioned {
            val loc = IntArray(2); view.getLocationOnScreen(loc)
            val wm = view.context.getSystemService(android.content.Context.WINDOW_SERVICE) as? android.view.WindowManager
            val screenH = if (android.os.Build.VERSION.SDK_INT >= 30) wm?.currentWindowMetrics?.bounds?.height() ?: 0
                else android.util.DisplayMetrics().also { @Suppress("DEPRECATION") wm?.defaultDisplay?.getRealMetrics(it) }.heightPixels
            if (screenH > 0) overshoot = (loc[1] + view.height - (screenH - navBottom)).coerceIn(0, screenH / 3)
        }
        .padding(bottom = with(density) { overshoot.toDp() })
}

/**
 * `statusBarsPadding()` for a dialog — but only the part the window hasn't already absorbed.
 *
 * The dialog reports a zero top inset, so this used to pad by the full status-bar height. That is
 * correct only when the window draws edge-to-edge behind the status bar (content top = 0). But One UI
 * (Samsung) positions the dialog window *below* the status bar and ignores setLayout — so the content
 * already starts at the status-bar bottom, and padding the full height again stacked a second empty
 * band above the player's name. That was the "too much space above the name" bug.
 *
 * So measure where the content actually begins on screen and add only the shortfall: full-bleed
 * window (top = 0) → the whole status bar; window already placed below the bar → nothing. No
 * per-device special-casing, same trick the input row uses at the bottom.
 */
@Composable
fun Modifier.chatHeaderInsets(): Modifier {
    val density = LocalDensity.current
    val statusTop = maxOf(WindowInsets.statusBars.getTop(density), SystemInsets.statusTopPx)
    // Where the header actually sits on screen, observed REACTIVELY. Reading getLocationOnScreen during
    // composition is stale on the first frame (reports 0), so the gap this method removes would flash
    // back until an unrelated recompose. onGloballyPositioned updates on the real layout pass instead.
    // Seed at 0 so before the first pass we pad the FULL status bar — i.e. err toward the old behaviour
    // (never under-pad and let the header slide under the bar).
    val view = LocalView.current
    var topOnScreen by remember { mutableIntStateOf(0) }
    val needed = (statusTop - topOnScreen).coerceAtLeast(0)
    // onGloballyPositioned fires AFTER a real layout pass, so getLocationOnScreen is fresh when we read
    // it here (unlike reading it inline during composition). The window doesn't move for the keyboard
    // (ADJUST_NOTHING), so this settles once and stays correct.
    return this
        .onGloballyPositioned {
            val loc = IntArray(2); view.getLocationOnScreen(loc); topOnScreen = loc[1]
        }
        .padding(top = with(density) { needed.toDp() })
}
