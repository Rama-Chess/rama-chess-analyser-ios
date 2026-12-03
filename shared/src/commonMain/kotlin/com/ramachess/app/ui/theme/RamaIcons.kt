package com.ramachess.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Icons lifted straight from the website's inline SVG set (`icon()` in play-online_live.html), so the
 * app and the site draw the same glyph. They are stroked 24×24 outlines, not filled Material icons —
 * `tint` on `Icon()` still recolours them because the stroke uses the current colour.
 */
object RamaIcons {

    /** The website's `chat` glyph: a rounded speech bubble with a tail (used for the Message button). */
    val Chat: ImageVector by lazy {
        strokeIcon(
            name = "RamaChat",
            pathData = "M21 11.5a8.4 8.4 0 0 1-8.5 8.5 8.6 8.6 0 0 1-4-1L3 21l1.5-5A8.4 8.4 0 0 1 12.5 3 8.4 8.4 0 0 1 21 11.5z"
        )
    }

    /**
     * Filled piece silhouettes, 24x24, for the faint watermark on cards (see ProKit.Watermark).
     * Simplified on purpose: at 12% alpha and 96dp a detailed glyph turns to mush, a silhouette reads.
     */
    val Knight: ImageVector by lazy {
        fillIcon("RamaKnight",
            "M6 21h12v-2H6v2zM7 18h10c0-3-1-5-3-7 1-1 2-2 2-4 0-2-1-3-3-3.5L11 2 9.5 4C8 4.5 7 5.5 6.5 7L5 9.5c-.3.6 0 1.2.6 1.4l2 .6c.3.1.6 0 .8-.2L9 10.5c-.5 2-1 3.5-2 5.5V18z")
    }
    val King: ImageVector by lazy {
        fillIcon("RamaKing",
            "M11 2h2v2h2v2h-2v2h-2V6H9V4h2V2zM8 9h8l1 4c1.5 1 2 2.5 2 4H5c0-1.5.5-3 2-4l1-4zM5 18h14v3H5v-3z")
    }
    val Pawn: ImageVector by lazy {
        fillIcon("RamaPawn",
            "M12 3a3 3 0 0 1 3 3 3 3 0 0 1-1.5 2.6L14 10h-4l.5-1.4A3 3 0 0 1 9 6a3 3 0 0 1 3-3zM9 11h6l1.5 6h-9L9 11zM6 18h12v3H6v-3z")
    }
    val Rook: ImageVector by lazy {
        fillIcon("RamaRook",
            "M6 3h3v2h2V3h2v2h2V3h3v5l-1.5 1.5V17H7.5V9.5L6 8V3zM5 18h14v3H5v-3z")
    }

    private fun fillIcon(name: String, pathData: String): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f
        ).addPath(
            pathData = addPathNodes(pathData),
            fill = SolidColor(Color.Black),      // replaced by Icon(tint = …)
        ).build()

    private fun strokeIcon(name: String, pathData: String, strokeWidth: Float = 2f): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f
        ).addPath(
            pathData = addPathNodes(pathData),
            fill = null,
            stroke = SolidColor(Color.Black),   // replaced by Icon(tint = …)
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ).build()
}
