package com.ramachess.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The 3D board's camera, light and tone.
 *
 * In August these were live sliders (a tuning screen that was never committed); the downloaded sets
 * (oct26) are ordinary PBR models that look right as authored, so the board now runs on these fixed
 * values. They stay in one object so a future tuning screen only has to change them and bump [rev].
 */
object Board3DTuning {
    /** Bumped when anything below changes; the board re-applies light and tone without a rebuild. */
    var rev by mutableStateOf(0)
        private set

    /** Vertical field of view, degrees. Every projection and every ray-cast reads this one value. */
    var fov = 32f   // owner, oct27 "natural view": a longer lens, like a photo - no stretched pieces at the edges
    /** Landscape camera elevation (radians above the board). Portrait has its own. */
    var elevation = 0.55f
    /** Multiplies the fitted camera distance: < 1 is closer. */
    var zoom = 0.74f   // owner, oct27: his pinched-in view is the default for every set and view

    /** Tone. */
    var shadowLift = 0.02f
    var warmth = 0.05f
    var contrast = 1.0f
    var saturation = 1.0f

    /** Light, in lux. Ambient (image-based) leads; the key shapes the pieces. */
    var ambient = 19_000f   // oct27 "realistic": the key light leads, so pieces get a real lit side and shadow   // oct26 (later): the studio reflections carry more light; 42k washed the whites out
    var keyLight = 88_000f
    /** Scales the bounce, rim and front fills together. */
    var fillLight = 0.75f

    /**
     * The Real Chess look (owner, oct27: "the 3D chessboard and pieces like Real Chess - recognisable, never matched with
     * the board"): our own mid-tone wooden board under every set, cream white pieces, dark walnut black pieces.
     * The tones multiply the set's own piece textures (linear RGB).
     */
    var woodBoard = true
    /** Ash / walnut grain on untextured pieces (oct27 "realistic"). */
    var woodGrain = true
    /** Varnished wood: the pieces' roughness (lower = glossier). The set's own roughness map still shapes it. */
    var pieceGloss = 0.42f   // nov05 "natural view": a touch less gloss, no specks
    var whiteTone = floatArrayOf(1.00f, 0.93f, 0.80f)
    var blackTone = floatArrayOf(0.50f, 0.48f, 0.46f)   // oct27: charcoal grey like Real Chess, not brown

    /**
     * The 3D move marks, per board (owner nov05: "match the board theme and look pro"): a tint that sits well on the
     * squares, never neon, semi-transparent with a soft edge. RGB are linear 0..1; [alpha] 0.35-0.55.
     * legal = move discs + capture rings + the hint's target; picked = the picked piece's / hint piece's square;
     * lastMove = the last move's frame; premove = a calm muted coral on every board.
     */
    /** The king in check: a red glow rising from under the king. */
    val CHECK_RED = floatArrayOf(0.90f, 0.05f, 0.05f)
    class MarkPalette(val legal: FloatArray, val picked: FloatArray, val lastMove: FloatArray, val premove: FloatArray, val hint: FloatArray, val alpha: Float)
    /**
     * "3D Moves colour" (owner nov06: "more professional colour for last played move, hint, tapping move, check, premove,
     * in all types of piece sets"): ONE language on every set and material, each kind of mark its own hue: sky blue = what
     * was played, Rama green = what I can play, violet = the hint, crimson = premove, red glow = check.
     * Colours are chosen to read on cream, walnut AND the marble's navy squares.
     */
    val MARKS = MarkPalette(
        legal = floatArrayOf(0.03f, 0.58f, 0.32f), picked = floatArrayOf(0.03f, 0.58f, 0.32f),
        // owner nov06 "I didn't like the yellow as last move": a calm sky blue, which stays clean on cream, walnut and navy
        lastMove = floatArrayOf(0.16f, 0.56f, 0.90f), premove = floatArrayOf(0.74f, 0.05f, 0.09f),
        hint = floatArrayOf(0.60f, 0.26f, 0.95f), alpha = 0.40f)
    /** One entry per 3D set id to tune a set on its own; anything not listed uses [MARKS]. */
    var markBySet: Map<String, MarkPalette> = emptyMap()
    @Suppress("UNUSED_PARAMETER")
    fun markPalette(setId: String, material: String): MarkPalette = markBySet[setId] ?: MARKS
    /**
     * Last move, by square shade (owner nov06, photo: a thin tint over a dark square turned muddy): a dark square takes more
     * colour so it stays that colour, a light one less. The square it landed on is a little stronger than the one it left,
     * so the direction reads at a glance.
     */
    const val LAST_MOVE_TO_DARK = 0.72f
    const val LAST_MOVE_TO_LIGHT = 0.52f
    const val LAST_MOVE_FROM_DARK = 0.56f
    const val LAST_MOVE_FROM_LIGHT = 0.36f

    fun changed() { rev++ }
}
