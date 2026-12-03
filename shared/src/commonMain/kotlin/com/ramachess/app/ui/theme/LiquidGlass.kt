// iOS port: liquid glass - the iOS 26 "Liquid Glass" look for the iPhone build (owner, nov05:
// "iOS has Liquid Glass like feature. So Rama Chess iOS should be liquid glass like too. Specially for
// Profile, Home"). NOT part of the Android app: this file exists only in ramachess-multiplatform, and the
// Android-ported screens call into it with one-line, `// iOS port: liquid glass` marked edits.
package com.ramachess.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/**
 * The glass recipe, as iOS 26 draws it:
 *  1. what is BEHIND the panel shows through, blurred (Haze backdrop blur where a [HazeState] is given;
 *     otherwise a translucent fill over the soft colour fields of [liquidBackdrop], which reads the same
 *     because those fields are already soft)
 *  2. a light tint so text on it stays readable (dark: smoked glass, light: milky glass)
 *  3. a specular sheen from the top-left, gone by the middle - a lit surface, not a flat one
 *  4. a faint glow along the bottom edge - light bent through the thickness of the glass
 *  5. a thin bright rim, brightest top-left, a second catch-light bottom-right
 */
object LiquidGlass {
    /** iOS (and desktop, for checking) = true; see com.ramachess.platform.isIosLook. */
    val enabled: Boolean get() = com.ramachess.platform.isIosLook

    /**
     * How much of the bottom of the page the floating glass tab bar covers. Non-zero only while the page
     * runs UNDER the bar (Home, upright), so IosScreen ends its scrolling column with this much space.
     * Set by RamaChessNavHost.
     */
    var barInset: Dp by mutableStateOf(0.dp)
}

/** A [HazeState] on iOS, null on the flat look (then every glass call falls back to its plain surface). */
@Composable
fun rememberGlassHaze(): HazeState? = if (LiquidGlass.enabled) rememberHazeState() else null

/** Marks the content a glass panel may blur (the NavHost under the tab bar). No-op when [state] is null. */
fun Modifier.glassSource(state: HazeState?): Modifier = if (state != null) hazeSource(state) else this

/**
 * The page under the glass = the app's own page colour (owner nov05: "background is green, doesn't match our
 * app"). Only two very faint neutral light patches, no colour, so the glass edges still catch some light.
 * Static - no animation, so it costs nothing per frame.
 */
fun Modifier.liquidBackdrop(): Modifier = composed {
    val dark = LocalDarkTheme.current
    val base = IosGroupedBg
    drawBehind {
        drawRect(base)
        val w = size.width
        val h = size.height
        val light = if (dark) Color.White else Color.Black
        fun field(a: Float, cx: Float, cy: Float, r: Float) {
            val center = Offset(w * cx, h * cy)
            val radius = w * r
            drawCircle(Brush.radialGradient(listOf(light.copy(alpha = a), Color.Transparent), center, radius), radius, center)
        }
        field(if (dark) 0.05f else 0.025f, 0.10f, 0.10f, 0.95f)
        field(if (dark) 0.035f else 0.02f, 0.95f, 0.85f, 0.80f)
    }
}

/** The readable tint of a glass panel on this theme. */
@Composable
fun glassTint(dark: Boolean = LocalDarkTheme.current): Color =
    if (dark) Color(0xFF202024).copy(alpha = 0.46f) else Color.White.copy(alpha = 0.55f)

/**
 * A Liquid Glass panel: blur (when [haze] is given) or translucent tint, sheen, edge glow and rim.
 * Apply where the card's own `.background(...)` would go; padding and content come after it.
 *
 * @param tint overrides the readable tint (e.g. a green-tinted glass); keep alpha around 0.4-0.6.
 * @param rim false when the caller already draws its own rim/border.
 */
fun Modifier.liquidGlass(
    shape: Shape,
    haze: HazeState? = null,
    tint: Color? = null,
    rim: Boolean = true,
    blurRadius: Dp = 26.dp,
): Modifier = composed {
    val dark = LocalDarkTheme.current
    val fill = tint ?: glassTint(dark)
    val page = IosGroupedBg
    this
        .clip(shape)
        .then(
            if (haze != null) Modifier.hazeEffect(
                haze,
                HazeStyle(
                    backgroundColor = page,
                    tints = listOf(HazeTint(fill)),
                    blurRadius = blurRadius,
                    noiseFactor = 0.03f,
                    fallbackTint = HazeTint(fill.copy(alpha = (fill.alpha + 0.35f).coerceAtMost(0.95f))),
                ),
            ) else Modifier.background(fill)
        )
        // Specular sheen.
        .background(
            Brush.linearGradient(
                0.0f to Color.White.copy(alpha = if (dark) 0.13f else 0.38f),
                0.45f to Color.Transparent,
                start = Offset.Zero,
                end = Offset.Infinite,
            ),
            shape,
        )
        // Edge glow at the bottom: light travelling through the glass and leaving at its lower edge.
        .background(
            Brush.verticalGradient(
                0.72f to Color.Transparent,
                1.0f to Color.White.copy(alpha = if (dark) 0.06f else 0.20f),
            ),
            shape,
        )
        .then(if (rim) Modifier.glassRim(shape, dark) else Modifier)
}

/** The rim alone: bright top-left, nearly gone mid-way, a second catch-light bottom-right. */
fun Modifier.glassRim(shape: Shape, dark: Boolean, width: Dp = 1.dp): Modifier = border(
    width = width,
    brush = Brush.linearGradient(
        0.0f to Color.White.copy(alpha = if (dark) 0.55f else 0.95f),
        0.40f to Color.White.copy(alpha = if (dark) 0.08f else 0.30f),
        1.0f to Color.White.copy(alpha = if (dark) 0.28f else 0.65f),
        start = Offset.Zero,
        end = Offset.Infinite,
    ),
    shape = shape,
)

/**
 * For the one-line edits in the ported screens: glass on iOS, the screen's own flat [opaque] surface on
 * the Android look. Use in place of `.clip(shape).background(IosCard)`.
 */
fun Modifier.glassOr(shape: Shape, opaque: Color, rim: Boolean = true): Modifier =
    if (LiquidGlass.enabled) liquidGlass(shape, rim = rim) else clip(shape).background(opaque)
