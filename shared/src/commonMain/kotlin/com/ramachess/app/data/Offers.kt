// Rama Chess Analyser - GPL-3.0. No gifts / offers in this app.
package com.ramachess.app.data

object Offers {
    val grants: List<Any> get() = emptyList()
    fun has(area: String, id: String): Boolean = false
    suspend fun refresh() {}
}
