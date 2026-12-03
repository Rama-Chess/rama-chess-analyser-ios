package com.ramachess.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ramachess.app.i18n.t
import com.ramachess.app.ui.theme.IosCard

/**
 * Skeleton loading (owner nov06: "the banner-like thing so the user thinks it is loading, YouTube and Instagram do this"):
 * grey shapes of the coming content with a soft light passing over them. Use it where CONTENT is on its way (a number, a
 * list, a page). A spinner stays where an ACTION runs (Send, Buy, a video being made) or a board is being set up.
 *
 * A place with no answer of its own when the network fails wraps its flag in [rememberStillLoading], so it never shimmers forever.
 */
class Shimmer internal constructor(internal val base: Color, internal val light: Color, internal val phase: State<Float>)

/** One moving light for a whole group of shapes. [onDark] = on a dark or coloured card, whatever the theme. */
@Composable
fun rememberShimmer(onDark: Boolean = false): Shimmer {
    val darkPage = IosCard.luminance() < 0.5f
    val base = when { onDark -> Color.White.copy(alpha = 0.18f); darkPage -> Color.White.copy(alpha = 0.09f); else -> Color(0xFFE4E6EA) }
    val light = when { onDark -> Color.White.copy(alpha = 0.42f); darkPage -> Color.White.copy(alpha = 0.20f); else -> Color(0xFFF6F7F9) }
    val tr = rememberInfiniteTransition(label = "shimmer")
    val phase = tr.animateFloat(0f, 1f, infiniteRepeatable(tween(1250, easing = LinearEasing), RepeatMode.Restart), label = "shimmerPhase")
    return remember(base, light, phase) { Shimmer(base, light, phase) }
}

/** One grey shape. Only the drawing follows the light, so a screen of these does not recompose on every frame. */
@Composable
fun SkeletonBox(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(6.dp), shimmer: Shimmer = rememberShimmer()) {
    Box(modifier.clip(shape).drawBehind {
        val w = size.width.coerceAtLeast(120f)
        val x = -w + shimmer.phase.value * (size.width + 2 * w)
        drawRect(Brush.linearGradient(listOf(shimmer.base, shimmer.light, shimmer.base), start = Offset(x, 0f), end = Offset(x + w, size.height * 0.3f)))
    })
}

/** A row like a player, a game or a message: round picture, two lines, a small action. */
@Composable
fun SkeletonRow(modifier: Modifier = Modifier, shimmer: Shimmer = rememberShimmer(), lineWidth: Float = 0.6f, action: Boolean = true) {
    Row(modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        SkeletonBox(Modifier.size(40.dp), CircleShape, shimmer)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            SkeletonBox(Modifier.fillMaxWidth(lineWidth).height(13.dp), shimmer = shimmer)
            Spacer(Modifier.height(7.dp))
            SkeletonBox(Modifier.fillMaxWidth(lineWidth * 0.62f).height(10.dp), shimmer = shimmer)
        }
        if (action) {
            Spacer(Modifier.width(12.dp))
            SkeletonBox(Modifier.width(62.dp).height(30.dp), RoundedCornerShape(10.dp), shimmer)
        }
    }
}

/** A whole list on its way: stands in for a page's spinner. The rows differ a little, like real content. */
@Composable
fun SkeletonList(modifier: Modifier = Modifier, rows: Int = 7, action: Boolean = false) {
    val shimmer = rememberShimmer()
    val label = t("Loading…")
    Column(modifier.fillMaxWidth().clipToBounds().semantics { contentDescription = label }.padding(vertical = 6.dp)) {
        repeat(rows) { i -> SkeletonRow(shimmer = shimmer, lineWidth = LINE_WIDTHS[i % LINE_WIDTHS.size], action = action) }
    }
}
private val LINE_WIDTHS = floatArrayOf(0.62f, 0.78f, 0.50f, 0.70f, 0.56f, 0.82f, 0.66f)

/** A number on its way, the size of its text. */
@Composable
fun SkeletonNumber(modifier: Modifier = Modifier, width: Int = 30, height: Int = 12, onDark: Boolean = false) {
    SkeletonBox(modifier.width(width.dp).height(height.dp), RoundedCornerShape(5.dp), rememberShimmer(onDark))
}

/** True while [loading], but for at most [maxMs]: with no network the shape gives way to the screen's own "–" or message. */
@Composable
fun rememberStillLoading(loading: Boolean, maxMs: Long = 8_000L): Boolean {
    var timedOut by remember { mutableStateOf(false) }
    LaunchedEffect(loading, maxMs) {
        timedOut = false
        if (loading) { kotlinx.coroutines.delay(maxMs); timedOut = true }
    }
    return loading && !timedOut
}
