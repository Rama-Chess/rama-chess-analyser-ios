package com.ramachess.app

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

/** Desktop exists only to compile and look at the screen on the Windows laptop. */
fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "Rama Chess Analyser",
        state = rememberWindowState(size = DpSize(420.dp, 900.dp)),
    ) {
        AnalyserAppRoot()
    }
}
