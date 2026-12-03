// Rama Chess Analyser: the Analyser page of Rama Chess as its own app, with Stockfish inside.
// GPL-3.0 (see LICENSE): Stockfish is GPL, so this whole app's source is open.
package com.ramachess.app

import android.content.AppContext
import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.ramachess.app.data.AppSettings
import com.ramachess.app.engine.StockfishEngine
import com.ramachess.app.i18n.I18n
import com.ramachess.app.ui.screens.AnalyserScreen
import com.ramachess.app.ui.theme.RamaChessTheme
import com.ramachess.platform.PlatformRoot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Start-up: settings, language, then the engine in the background. Safe to call more than once. */
object AppStartup {
    private var done = false

    fun run(context: Context = AppContext) {
        if (done) return
        done = true
        AppSettings.init(context)
        I18n.init(context)
        com.ramachess.app.data.DiagLog.init(context)
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                StockfishEngine.getInstance(context)
            } catch (_: Throwable) { /* the screen shows "engine not available" */ }
        }
    }
}

/** The whole app: one screen, the Analyser. */
@Composable
fun AnalyserAppRoot() {
    remember { AppStartup.run(); true }
    PlatformRoot {
        CompositionLocalProvider(LocalContext provides AppContext) {
            RamaChessTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    // Two screens: the Analyser and Engines (download / delete engine brains, see storage).
                    val nav = remember { androidx.navigation.NavController("analyser", setOf("analyser", "engines")) }
                    when (nav.stack.lastOrNull()) {
                        "engines" -> {
                            androidx.activity.compose.BackHandler { nav.popBackStack() }
                            com.ramachess.app.ui.screens.EnginesScreen(nav)
                        }
                        else -> AnalyserScreen(nav)
                    }
                }
            }
        }
    }
}
