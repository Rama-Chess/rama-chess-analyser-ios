// Rama Chess Analyser - GPL-3.0. Free = any engine, 2 at once (owner dec04); the subscription lifts the limit. No daily counters.
package com.ramachess.app.data

object Entitlements {
    /** EngineStore ids that are free. */
    val FREE_ENGINES: Set<String> = setOf("sf19", "sf19lite", "stockfish")
    // owner dec04: free = ANY engine, but only 2 at once (PlanCaps.FREE_VALUES.enginesAtOnce); Pro = no limit
    fun engineLocked(id: String): Boolean = false
    fun analyserEngineLocked(name: String): Boolean = false
    fun eveEngineLocked(name: String): Boolean = false
    fun canTopic(key: String): Boolean = true
    fun canReviewToday(): Boolean = true
    fun countsReviews(): Boolean = false
}
