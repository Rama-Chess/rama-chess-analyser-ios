// Rama Chess Analyser - GPL-3.0. Free = Stockfish 19 + Stockfish 19 Lite only (owner dec05); Pro opens every engine. No daily counters.
package com.ramachess.app.data

object Entitlements {
    /** EngineStore ids that are free. */
    val FREE_ENGINES: Set<String> = setOf("sf19", "sf19lite", "stockfish")
    // owner dec05: "Free users should have only sf19 and sf19 lite engine. They cant download any other engines.
    // Only Paid users can download and use." -> every other engine is locked (no download, no add, no use) until Pro.
    fun engineLocked(id: String): Boolean = id !in FREE_ENGINES
    fun analyserEngineLocked(name: String): Boolean = false
    fun eveEngineLocked(name: String): Boolean = false
    fun canTopic(key: String): Boolean = true
    fun canReviewToday(): Boolean = true
    fun countsReviews(): Boolean = false
}
