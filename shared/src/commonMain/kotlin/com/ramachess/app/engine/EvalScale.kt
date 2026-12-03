package com.ramachess.app.engine

/**
 * Maps an engine evaluation (in pawns, from White's perspective) to the eval-bar fill percent.
 *
 * LINEAR −5..+5 pawn scale so the visual split matches the number:
 *  - 0.0  -> 50% (half green / half grey)
 *  - −1.8 -> 32% (clearly under half toward Black's side)
 *  - +5.0 -> 100% (fully green)
 *  - −5.0 -> 0%   (fully grey)
 *
 * Forced mate evaluations (±100) clamp to ±5 and therefore render as a fully solid bar for the
 * winning side, with zero sliver of the opposite colour.
 */
object EvalScale {
    fun whitePercent(evWhite: Double): Float =
        ((evWhite.coerceIn(-5.0, 5.0) + 5.0) / 10.0 * 100.0).toFloat().coerceIn(0f, 100f)
}
