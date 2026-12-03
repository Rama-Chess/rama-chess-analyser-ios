// Rama Chess Analyser - GPL-3.0. Free = Stockfish only; the subscription opens every engine. No daily counters.
package com.ramachess.app.data

object Entitlements {
    /** EngineStore ids that are free. */
    val FREE_ENGINES: Set<String> = setOf("sf19", "sf19lite", "stockfish")
    private val FREE_NAMES = setOf("Stockfish", "Stockfish 19", "Stockfish 19 Lite")
    fun engineLocked(id: String): Boolean = !SessionManager.isPremium && id !in FREE_ENGINES
    fun analyserEngineLocked(name: String): Boolean = !SessionManager.isPremium && name !in FREE_NAMES
    fun eveEngineLocked(name: String): Boolean = !SessionManager.isPremium && name !in FREE_NAMES
    fun canTopic(key: String): Boolean = true
    fun canReviewToday(): Boolean = true
    fun countsReviews(): Boolean = false
}
