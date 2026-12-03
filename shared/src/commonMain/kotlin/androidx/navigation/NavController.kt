// Rama Chess Analyser - GPL-3.0. A tiny stand-in for androidx.navigation: a stack of route names.
package androidx.navigation

import androidx.compose.runtime.mutableStateListOf

class NavDestination(val route: String?)

class NavController(start: String, private val known: Set<String>) {
    val stack = mutableStateListOf(start)
    val currentDestination: NavDestination? get() = NavDestination(stack.lastOrNull())
    fun navigate(route: String) { if (route in known && stack.lastOrNull() != route) stack.add(route) }
    fun popBackStack(): Boolean = if (stack.size > 1) { stack.removeAt(stack.size - 1); true } else false
}
