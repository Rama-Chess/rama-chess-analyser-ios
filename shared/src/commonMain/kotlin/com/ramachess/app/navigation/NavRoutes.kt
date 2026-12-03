package com.ramachess.app.navigation

/** Rama Chess Analyser: two screens. Routes the Analyser links to that do not exist here are simply not opened. */
sealed class NavRoutes(val route: String) {
    data object Analyser : NavRoutes("analyser")
    data object Engines : NavRoutes("engines")
    data object PositionSetup : NavRoutes("position_setup")
    data object ScanPosition : NavRoutes("scan_position")
    data object GameSetup : NavRoutes("game_setup")
}
