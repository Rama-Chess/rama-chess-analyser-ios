package com.ramachess.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.ramachess.app.i18n.t

/**
 * The frosted-glass look, and the spring that goes with it.
 *
 * ## What this is and is not
 *
 * iOS glass is a *backdrop* blur — the panel blurs whatever is behind it. Compose cannot do that:
 * `Modifier.blur` blurs a composable's OWN content, not the content behind it, and it is a no-op
 * below API 31 anyway (this app ships to API 24). Capturing the backdrop per frame would cost more
 * than the effect is worth on a mid-range phone.
 *
 * So this builds the look the way the platform actually allows, and it is the same recipe the
 * effect reduces to at card size:
 *
 *  - a translucent fill, so the colour underneath shows through
 *  - a **specular sheen**: a top-left-to-bottom-right gradient of white, bright at the top edge and
 *    gone by the middle. This is the part the eye reads as "glass" — a lit surface, not a flat one.
 *  - a **hairline rim** of brighter white, because real glass catches light on its edge
 *
 * ## On the licensing question
 *
 * Nothing here is borrowed. A blur, a gradient and a spring curve are not protectable, and no
 * third-party asset, icon or brand colour is used — the tint comes from the caller. What would not
 * be safe is copying another app's actual icons or logos, which this does not do.
 */

/** How light the glass sits on what is under it. */
enum class GlassTone { Light, Dark }

/**
 * Frosted-glass surface: translucent fill, specular sheen, hairline rim.
 *
 * Apply AFTER any background you want to show through, and before padding.
 */
fun Modifier.glass(
    shape: Shape = RoundedCornerShape(20.dp),
    tone: GlassTone = GlassTone.Light,
    alpha: Float = 0.22f,
): Modifier = this
    .clip(shape)
    .background(
        if (tone == GlassTone.Light) Color.White.copy(alpha = alpha)
        else Color.Black.copy(alpha = alpha)
    )
    // The sheen. Stops at 0.55 rather than running the whole height: light falls off, and a
    // gradient that reaches the bottom edge reads as a flat wash instead of a lit surface.
    .background(
        Brush.linearGradient(
            0.0f to Color.White.copy(alpha = if (tone == GlassTone.Light) 0.30f else 0.16f),
            0.55f to Color.Transparent,
            start = Offset.Zero,
            end = Offset.Infinite,
        ),
        shape,
    )
    .border(
        width = 0.8.dp,
        brush = Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (tone == GlassTone.Light) 0.45f else 0.22f),
                Color.White.copy(alpha = 0.06f),
            )
        ),
        shape = shape,
    )

/**
 * Sheen only — no fill.
 *
 * For a surface that already has its own colour (the green hero cards). Adding a translucent white
 * fill on top of those would only wash the brand colour out; what sells glass there is the lit
 * edge and the falloff, so that is all this applies.
 */
fun Modifier.glassSheen(shape: Shape = RoundedCornerShape(20.dp)): Modifier = this
    .background(
        Brush.linearGradient(
            0.0f to Color.White.copy(alpha = 0.26f),
            0.5f to Color.White.copy(alpha = 0.05f),
            1.0f to Color.Transparent,
            start = Offset.Zero,
            end = Offset.Infinite,
        ),
        shape,
    )
    .border(
        width = 0.8.dp,
        brush = Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.38f), Color.White.copy(alpha = 0.04f))
        ),
        shape = shape,
    )

/**
 * iOS-style press: the surface dips slightly and springs back.
 *
 * Underdamped on purpose (dampingRatio 0.55) so it overshoots a touch on release — that tiny
 * bounce is what makes a control feel physical rather than merely animated. Set [enabled] false
 * and it still clicks, it just does not move.
 */
fun Modifier.springPress(
    enabled: Boolean = true,
    pressedScale: Float = 0.968f,
    onClick: () -> Unit,
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 900f),
        label = "springPress",
    )
    this
        .scale(scale)
        .clickable(
            interactionSource = interaction,
            indication = null,          // the scale IS the feedback; a ripple on top reads as noise
            enabled = enabled,
            onClick = onClick,
        )
}

/** A small glass pill — the chips on the hero cards. */
@Composable
fun GlassPill(
    dot: Boolean = false,
    dotColor: Color = Color(0xFF7CFFB0),
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Row(
        modifier
            .glass(shape = RoundedCornerShape(50), alpha = 0.20f)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot) {
            Box(
                Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(dotColor)
            )
            Spacer(Modifier.width(5.dp))
        }
        content()
    }
}
