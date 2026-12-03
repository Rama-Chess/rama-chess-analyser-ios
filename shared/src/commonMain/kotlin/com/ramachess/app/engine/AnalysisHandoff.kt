package com.ramachess.app.engine

import kotlin.concurrent.Volatile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * Lightweight one-shot channel for loading a finished game or puzzle into the Analyser.
 *
 * A screen sets [pendingTreeJson] (preferred) or [pendingPgn], then navigates to the Analyser
 * route; the Analyser consumes whichever is set on entry and clears it.
 */
object AnalysisHandoff {
    @Volatile var pendingTreeJson: String? = null
    @Volatile var pendingPgn: String? = null
    @Volatile var pendingFen: String? = null
    /** Show the board from Black's side (true) / White's (false); null = decide from the game's result.
     *  A puzzle sets it to the SOLVER's side (owner, oct20: Black to move -> Black at the bottom). */
    @Volatile var pendingFlip: Boolean? = null

    /** "Review" (nov03): after loading the handed-off game the Analyser starts the Game Review at once. */
    @Volatile var pendingReview: Boolean = false

    /** A shared game link (owner nov06, /g/<id>): open the handed-off PGN at its LAST move, not the start. */
    @Volatile var pendingAtEnd: Boolean = false

    fun hasPending() = pendingTreeJson != null || pendingPgn != null || pendingFen != null

    // Owner nov06: Review / Analyse in Recent games go to the page AT ONCE; the game is read from the server after that.
    /** True while the Analyser is open and its game is still on the way. */
    var loadingGame by androidx.compose.runtime.mutableStateOf(false)
        private set
    /** Bumped when a game that was on the way has arrived: the Analyser takes it then. */
    var arrivedTick by androidx.compose.runtime.mutableIntStateOf(0)
        private set
    private var loadToken by androidx.compose.runtime.mutableIntStateOf(0)
    /** The newest load's number. A page cancels only the load it holds. */
    val ticket: Int get() = loadToken

    /** Before navigating. Returns the ticket for [arrive]. */
    fun beginLoad(): Int { loadingGame = true; return ++loadToken }
    /** The game is in the pending fields (or failed). False = the player left meanwhile: nothing is waiting for it. */
    fun isCurrent(ticket: Int) = ticket == loadToken
    fun arrive(ticket: Int) { if (ticket != loadToken) return; loadingGame = false; arrivedTick++ }
    /** The player left the Analyser while the game was on the way. [held] = the load this page holds: an older page going away cannot end a newer load. */
    fun cancelLoad(held: Int = loadToken) { if (loadingGame && held == loadToken) { loadToken++; loadingGame = false } }
}

/** Seed for the shared position editor when opened from the Analyser (Position Setup). */
object PositionSetupSeed {
    @Volatile var fen: String? = null
    @Volatile var imageUri: String? = null   // reference image for Image -> Position
}
