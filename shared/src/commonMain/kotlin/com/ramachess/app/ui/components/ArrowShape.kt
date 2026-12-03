package com.ramachess.app.ui.components

import kotlin.math.abs
import kotlin.math.hypot

/**
 * THE chess arrow of the app - one spec for the Analyser board ([ChessBoard]) and the videos (VideoRenderer,
 * VideoStyleRenderer), so an arrow in Make Video looks exactly like the same arrow in the Analyser (owner, nov03).
 *
 * Ported 1:1 from ramachess.com's `rc-arrow-module.js` (ANALYSIS-RULES 10.2a): chess.com proportions, a real
 * point, knight moves L-shaped with the LONG leg travelled first and a squared-off elbow. Shaft and head are ONE
 * closed polygon, filled once at [ALPHA] - a line plus a separate triangle overlaps, and with a translucent
 * colour the overlap double-darkens into a seam at the base of the head.
 *
 * Plain numbers only (no Compose, no android.graphics), so every renderer builds its own Path from [outline].
 */
object ArrowShape {
    const val SHAFT_HALF = 0.118f   // half the shaft width (23.6% of a square)
    const val HEAD_HALF = 0.28f     // half the head width  (56%)
    const val HEAD_LEN = 0.44f      // length of the head   (44%)
    const val START = 0.26f         // tail offset out of the from-square centre
    const val TIP_IN = 0.10f        // the point stops this far inside the to-square
    /** Every arrow is drawn at this opacity, whatever alpha its colour came with (the website's 0.60). */
    const val ALPHA = 0.60f

    const val STRAIGHT = 0
    /** A knight move whose long leg is the vertical one (rank delta 2). */
    const val KNIGHT_VERT = 1
    /** A knight move whose long leg is the horizontal one (file delta 2). */
    const val KNIGHT_HORIZ = 2

    /** Which shape a move from (file, rank) to (file, rank) gets: a 1x2 / 2x1 delta is unique to a knight. */
    fun kind(fromFile: Int, fromRank: Int, toFile: Int, toRank: Int): Int {
        val df = abs(toFile - fromFile); val dr = abs(toRank - fromRank)
        return when {
            df == 1 && dr == 2 -> KNIGHT_VERT
            df == 2 && dr == 1 -> KNIGHT_HORIZ
            else -> STRAIGHT
        }
    }

    /** [kind] for square indexes 0..63 (rank * 8 + file). */
    fun kindOfIdx(from: Int, to: Int): Int = kind(from % 8, from / 8, to % 8, to / 8)

    /**
     * The closed outline (x0, y0, x1, y1 ...) of an arrow from the centre (ax, ay) to the centre (bx, by), on a
     * board of [sq]-pixel squares. Null when it is too short to draw.
     */
    fun outline(ax: Float, ay: Float, bx: Float, by: Float, sq: Float, kind: Int): FloatArray? =
        if (kind == STRAIGHT) straight(ax, ay, bx, by, sq) else knight(ax, ay, bx, by, sq, kind == KNIGHT_VERT)

    private fun sign(n: Float): Float = if (n > 0f) 1f else if (n < 0f) -1f else 0f

    private fun straight(ax0: Float, ay0: Float, bx0: Float, by0: Float, sq: Float): FloatArray? {
        val w = sq * SHAFT_HALF; val head = sq * HEAD_LEN; val half = sq * HEAD_HALF
        val start = sq * START; val tipIn = sq * TIP_IN
        val dx = bx0 - ax0; val dy = by0 - ay0
        val len = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        if (len < 0.5f) return null
        val ux = dx / len; val uy = dy / len
        val nx = -uy; val ny = ux
        val ax = ax0 + ux * start; val ay = ay0 + uy * start
        val reach = len - start - tipIn
        if (reach <= 0.5f) return null
        val tx = ax + ux * reach; val ty = ay + uy * reach          // the point
        val bx = tx - ux * head; val by = ty - uy * head            // base of the head
        return floatArrayOf(
            ax + nx * w, ay + ny * w,
            bx + nx * w, by + ny * w,
            bx + nx * half, by + ny * half,
            tx, ty,
            bx - nx * half, by - ny * half,
            bx - nx * w, by - ny * w,
            ax - nx * w, ay - ny * w,
        )
    }

    /**
     * The bent L, long leg travelled first, elbow mitred square. The legs are perpendicular, so each offset edge
     * meets its neighbour at corner +/- (n1 + n2) * w, which is what squares the elbow off.
     */
    private fun knight(ax0: Float, ay0: Float, bx0: Float, by0: Float, sq: Float, vertLong: Boolean): FloatArray? {
        val w = sq * SHAFT_HALF; val head = sq * HEAD_LEN; val half = sq * HEAD_HALF
        val start = sq * START; val tipIn = sq * TIP_IN
        val cx = if (vertLong) ax0 else bx0
        val cy = if (vertLong) by0 else ay0
        val d1x = sign(cx - ax0); val d1y = sign(cy - ay0)
        val d2x = sign(bx0 - cx); val d2y = sign(by0 - cy)
        if ((d1x == 0f && d1y == 0f) || (d2x == 0f && d2y == 0f)) return null
        val n1x = -d1y; val n1y = d1x
        val n2x = -d2y; val n2y = d2x
        val ax = ax0 + d1x * start; val ay = ay0 + d1y * start
        val tx = bx0 - d2x * tipIn; val ty = by0 - d2y * tipIn
        val bx = tx - d2x * head; val by = ty - d2y * head
        return floatArrayOf(
            ax + n1x * w, ay + n1y * w,
            cx + (n1x + n2x) * w, cy + (n1y + n2y) * w,
            bx + n2x * w, by + n2y * w,
            bx + n2x * half, by + n2y * half,
            tx, ty,
            bx - n2x * half, by - n2y * half,
            bx - n2x * w, by - n2y * w,
            cx - (n1x + n2x) * w, cy - (n1y + n2y) * w,
            ax - n1x * w, ay - n1y * w,
        )
    }

    // iOS port: androidPath() (an android.graphics.Path for the video renderers) is parked with them.

    fun androidPath(pts: FloatArray): android.graphics.Path = android.graphics.Path().apply {
        moveTo(pts[0], pts[1])
        var i = 2
        while (i + 1 < pts.size) { lineTo(pts[i], pts[i + 1]); i += 2 }
        close()
    }
}
