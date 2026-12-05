package com.ramachess.app

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController

/** The view controller the Swift app shows: `MainViewControllerKt.MainViewController()`. */
fun MainViewController(): UIViewController {
    watchLifecycle()
    ciEngines()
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


/**
 * CI check only (simulator, `simctl launch ... -ciEngines sf19,ethereal,weiss`): Pro on, those engines in the Analyser,
 * all analysing from the start - the screenshot must show EVERY row with lines (owner dec05: row 1 did not analyse).
 * Never active on a phone: launch arguments cannot be given there, and it checks for the simulator too.
 */
private fun ciEngines() {
    val env = platform.Foundation.NSProcessInfo.processInfo.environment
    if (env["SIMULATOR_DEVICE_NAME"] == null) return
    val list = platform.Foundation.NSUserDefaults.standardUserDefaults.stringForKey("ciEngines") ?: return
    com.ramachess.app.data.Subscription.ciPro = true
    com.ramachess.app.data.Subscription.active = true
    com.ramachess.app.ui.screens.AnalyserSession.analysing = true
    android.content.AppContext.getSharedPreferences("rama_engines", android.content.Context.MODE_PRIVATE)
        .edit().putString("list", list).apply()
    android.util.Log.i("CI", "ciEngines: $list")
}
