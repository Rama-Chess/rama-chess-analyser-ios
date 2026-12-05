package com.ramachess.app

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController

/** The view controller the Swift app shows: `MainViewControllerKt.MainViewController()`. */
fun MainViewController(): UIViewController {
    watchLifecycle()
    return ComposeUIViewController { AnalyserAppRoot() }
}

private var watching = false

/**
 * Owner dec05 (heat, crashes): the engine runs inside the app, so it must stop when the app goes to the background
 * (it used to keep every core busy until iOS suspended the app, and the stall watchdog then restarted it on return),
 * and give back its big Hash when iOS warns that memory is low (else iOS kills the app).
 */
private fun watchLifecycle() {
    if (watching) return
    watching = true
    val nc = platform.Foundation.NSNotificationCenter.defaultCenter
    val q = platform.Foundation.NSOperationQueue.mainQueue
    nc.addObserverForName(platform.UIKit.UIApplicationDidEnterBackgroundNotification, null, q) { _ ->
        runCatching { com.ramachess.app.ui.screens.AnalyserSession.pauseForBackground(android.content.AppContext) }
        runCatching { com.ramachess.app.engine.StockfishEngine.stopAllAnalysis(android.content.AppContext) }
    }
    nc.addObserverForName(platform.UIKit.UIApplicationDidReceiveMemoryWarningNotification, null, q) { _ ->
        runCatching { com.ramachess.app.engine.StockfishEngine.onMemoryWarning() }
    }
}
