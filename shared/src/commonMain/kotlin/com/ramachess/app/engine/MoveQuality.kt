package com.ramachess.app.engine

import androidx.compose.ui.graphics.Color
import kotlin.math.exp

/**
 * Move-quality classes mirroring analyser.html's `classifyMove`/`FB_ICONS`.
 * Colors and badge icons are taken verbatim from the website (assets badges svg files).
 */
enum class MoveQuality(val id: String, val label: String, val color: Color) {
    BRILLIANT("brilliant", "Brilliant", Color(0xFF0BA5B8)),
    GREAT("great", "Great", Color(0xFFD4A017)),
    BEST("best", "Best", Color(0xFF10715C)),
    EXCELLENT("excellent", "Excellent", Color(0xFF2B7A5E)),
    GOOD("good", "Good", Color(0xFF5A9270)),
    BOOK("book", "Book", Color(0xFF6B4F3A)),
    INACCURACY("inaccuracy", "Inaccuracy", Color(0xFFE89B3A)),
    MISTAKE("mistake", "Mistake", Color(0xFFD4621E)),
    MISSED_WIN("missedWin", "Missed win", Color(0xFF4A5582)),
    BLUNDER("blunder", "Blunder", Color(0xFFB02030));

    /** The move-quality icon: the round grade set Game Review uses (owner nov05: "update the Feedback icons"). */
    val badgeAsset: String get() = "file:///android_asset/badges/grades/$id.svg"
}

object MoveClassifier {
    // analyser.html winPercent(): logistic curve on centipawns.
    fun winPercent(evalPawns: Double): Double {
        val cp = evalPawns * 100.0
        return 50 + 50 * (2 / (1 + exp(-0.00368208 * cp)) - 1)
    }

    /**
     * Classifies one move. Evals are from White's POV (pawns). isMateDelivered = the move
     * gives checkmate. Order matches analyser.html (with Missed-win checked before Mistake so
     * the badge can actually surface, as the site intends).
     */
    fun classify(
        evBeforeWhite: Double,
        evAfterWhite: Double,
        moverIsWhite: Boolean,
        isBest: Boolean,
        isCapture: Boolean,
        isSacrifice: Boolean,
        wasInCheck: Boolean,
        isMateDelivered: Boolean,
        isBook: Boolean,
        /** owner dec05+dec06: a masters' move (master book / Opening Explorer list) is Book whatever the score says */
        isMasterMove: Boolean = false,
    ): MoveQuality {
        if (isMasterMove) return MoveQuality.BOOK
        if (isMateDelivered) return MoveQuality.BEST
        val sign = if (moverIsWhite) 1.0 else -1.0
        val wpBefore = winPercent(evBeforeWhite * sign)
        val wpAfter = winPercent(evAfterWhite * sign)
        val wpLoss = (wpBefore - wpAfter).coerceAtLeast(0.0)
        // a book move is Book only while it is sound (owner nov06), the same rule as the Game Review
        if (isBook && wpLoss < com.ramachess.app.engine.review.ReviewGrader.BOOK_MAX_DROP) return MoveQuality.BOOK

        if (wpLoss >= 20) return MoveQuality.BLUNDER
        if (wpBefore >= 80 && !isBest && wpLoss in 10.0..20.0) return MoveQuality.MISSED_WIN
        if (wpLoss >= 10) return MoveQuality.MISTAKE
        if (wpLoss >= 5) return MoveQuality.INACCURACY

        if (isBest && wpBefore <= 75 && wpAfter >= 55 && wpLoss <= 1 && !wasInCheck && isSacrifice) {
            return MoveQuality.BRILLIANT
        }
        if (isBest) return MoveQuality.BEST
        if (wpLoss <= 1 && isCapture) return MoveQuality.GREAT
        if (wpLoss <= 3) return MoveQuality.EXCELLENT
        return MoveQuality.GOOD
    }

    /**
     * Classification matching the user's spec (chess.com-style), using best/2nd-best lines and
     * the disadvantage (in pawns, from the mover's POV) the move conceded.
     */
    fun classifyNew(
        evBeforeWhite: Double,
        evAfterWhite: Double,
        moverIsWhite: Boolean,
        isBest: Boolean,
        isSecond: Boolean,
        isSacrifice: Boolean,
        isBook: Boolean
    ): MoveQuality {
        val sign = if (moverIsWhite) 1.0 else -1.0
        // chess.com / lichess classify on the WIN-PROBABILITY a move concedes, not raw centipawns —
        // a 1-pawn slip in a sharp position can flip the game, while in a dead-won position it doesn't
        // matter. winPercent() is the same logistic curve the website uses.
        val wpBefore = winPercent(evBeforeWhite * sign)
        val wpAfter = winPercent(evAfterWhite * sign)
        val loss = (wpBefore - wpAfter).coerceAtLeast(0.0)   // win% conceded (mover POV)
        if (isBook && loss < com.ramachess.app.engine.review.ReviewGrader.BOOK_MAX_DROP) return MoveQuality.BOOK   // sound book only (nov06)

        // Brilliant: a sound sacrifice that is the engine's top move and keeps a winning/strong stance.
        if (isSacrifice && isBest && wpAfter >= 55.0 && loss <= 2.0) return MoveQuality.BRILLIANT
        // Missed win: was clearly winning, threw away most of it, and it wasn't the best move.
        if (wpBefore >= 80.0 && loss in 10.0..20.0 && !isBest) return MoveQuality.MISSED_WIN

        // Win%-loss thresholds (chess.com-style): the fix for "should be inaccuracy, shows good".
        if (loss >= 20.0) return MoveQuality.BLUNDER
        if (loss >= 10.0) return MoveQuality.MISTAKE
        if (loss >= 5.0)  return MoveQuality.INACCURACY

        if (isBest) return MoveQuality.BEST
        if (loss <= 2.0 || isSecond) return MoveQuality.EXCELLENT
        return MoveQuality.GOOD   // 2%..5% win loss = a small slip, not clean enough for Excellent
    }

    /** Small built-in opening prefixes (SAN) so common lines get the Book badge. */
    private val OPENINGS: List<List<String>> = listOf(
        listOf("e4", "e5", "Nf3", "Nc6", "Bb5", "a6"),          // Ruy Lopez
        listOf("e4", "e5", "Nf3", "Nc6", "Bc4"),                 // Italian
        listOf("e4", "c5", "Nf3", "d6", "d4", "cxd4", "Nxd4"),   // Sicilian Open
        listOf("e4", "c5", "Nf3", "Nc6"),                        // Sicilian
        listOf("e4", "e6", "d4", "d5"),                          // French
        listOf("e4", "c6", "d4", "d5"),                          // Caro-Kann
        listOf("e4", "e5", "Nf3", "Nf6"),                        // Petroff
        listOf("d4", "d5", "c4", "e6"),                          // QGD
        listOf("d4", "d5", "c4", "dxc4"),                        // QGA
        listOf("d4", "Nf6", "c4", "g6"),                         // King's Indian / Grünfeld
        listOf("d4", "Nf6", "c4", "e6"),                         // Nimzo/Queen's Indian
        listOf("c4"),                                            // English
        listOf("Nf3"),                                           // Reti
        listOf("e4", "d5"),                                      // Scandinavian
        listOf("e4", "e5", "Nf3", "Nc6", "d4")                   // Scotch
    )

    /** True if the SAN sequence so far (length plies) still matches a known opening prefix. */
    fun isBookSan(sansSoFar: List<String>): Boolean {
        if (sansSoFar.isEmpty() || sansSoFar.size > 12) return false
        val norm = sansSoFar.map { it.trimEnd('+', '#', '!', '?') }
        return OPENINGS.any { line ->
            line.size >= norm.size && norm.indices.all { norm[it] == line[it] }
        }
    }
}
