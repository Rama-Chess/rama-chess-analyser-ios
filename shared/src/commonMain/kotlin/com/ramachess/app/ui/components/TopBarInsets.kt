package com.ramachess.app.ui.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/**
 * The top bar of every page of the Analyser (owner dec04): BELOW the clock / battery row, never on it (the Engines
 * page's "Back" sat on the clock), and close to it (the home page had a big empty band). The iPhone's safe area
 * (54-59 pt with the Dynamic Island) ends well below the status icons, so the bar may start 8 dp into it.
 */
@Composable
fun Modifier.appTopBarPadding(): Modifier {
    val top = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() }
    return this.padding(top = if (top > 30.dp) top - 8.dp else top)
}
