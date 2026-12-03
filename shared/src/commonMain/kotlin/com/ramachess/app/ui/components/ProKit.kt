package com.ramachess.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ramachess.app.ui.theme.RamaGreen

/**
 * The card language of the 2026-09 redesign (the owner's ChatGPT mockups, matched here).
 *
 * Every card in the app shares three things: a thin light rim that reads as an edge rather than a
 * shadow, a gradient that falls from the card's own colour to a deeper version of it, and a large
 * faint icon in the right half - a watermark that gives each card a subject without adding a word.
 * One recipe, so Home, Training, Play and Puzzles cannot drift apart again.
 */

/** A rim: one hairline of light, brighter at the top, on any card. */
fun Modifier.proRim(shape: Shape, tint: Color = Color.White, top: Float = 0.22f, bottom: Float = 0.05f): Modifier = this
    .border(
        width = 1.dp,
        brush = Brush.verticalGradient(listOf(tint.copy(alpha = top), tint.copy(alpha = bottom))),
        shape = shape,
    )

/** A coloured card: the accent at the top-left falling to a deeper version at the bottom-right. */
fun Modifier.proGradient(accent: Color, shape: Shape, depth: Float = 0.62f): Modifier = this
    .clip(shape)
    .background(
        Brush.linearGradient(
            0.0f to accent,
            1.0f to lerpToBlack(accent, depth),
            start = Offset.Zero,
            end = Offset.Infinite,
        ),
        shape,
    )
    .background(
        // The lit edge: light from the top-left, gone by the middle.
        Brush.linearGradient(
            0.0f to Color.White.copy(alpha = 0.16f),
            0.5f to Color.Transparent,
            start = Offset.Zero,
            end = Offset.Infinite,
        ),
        shape,
    )

/** A dark card with a faint green rim, for content on the page background (Continue, lists). */
fun Modifier.proDarkCard(shape: Shape, surface: Color): Modifier = this
    .clip(shape)
    .background(surface)
    .background(
        Brush.verticalGradient(listOf(RamaGreen.copy(alpha = 0.10f), Color.Transparent)),
        shape,
    )
    .proRim(shape, tint = RamaGreen, top = 0.45f, bottom = 0.12f)

/**
 * The watermark: a large faint icon anchored to the right edge, slightly rotated so it reads as
 * decoration rather than as a second button. Place it FIRST inside a Box so the content draws over it.
 */
@Composable
fun BoxScope.Watermark(icon: ImageVector, tint: Color = Color.White, alpha: Float = 0.12f, size: Dp = 96.dp) {
    Icon(
        icon,
        contentDescription = null,
        tint = tint.copy(alpha = alpha),
        modifier = Modifier
            .align(Alignment.CenterEnd)
            .offset(x = 10.dp, y = 6.dp)
            .size(size)
            .rotate(-12f),
    )
}

private fun lerpToBlack(c: Color, t: Float): Color =
    Color(c.red * (1f - t), c.green * (1f - t), c.blue * (1f - t), c.alpha)

/**
 * The faint chess-piece scene behind a page, from the mockups: a king and a queen-sized pawn low on
 * the right, a knight low on the left, all at a few percent so they read as texture, never as content.
 * Place it FIRST inside a Box that fills the page; the page content draws over it.
 */
@Composable
fun BoxScope.ChessBackdrop(tint: Color = com.ramachess.app.ui.theme.RamaDark, alpha: Float = 0.045f) {
    Icon(
        com.ramachess.app.ui.theme.RamaIcons.King, null, tint = tint.copy(alpha = alpha),
        modifier = Modifier.align(Alignment.BottomEnd).offset(x = 28.dp, y = 30.dp).size(300.dp).rotate(-8f),
    )
    Icon(
        com.ramachess.app.ui.theme.RamaIcons.Pawn, null, tint = tint.copy(alpha = alpha * 0.8f),
        modifier = Modifier.align(Alignment.BottomEnd).offset(x = (-150).dp, y = 60.dp).size(190.dp).rotate(6f),
    )
    // One piece high on the right too: Home's cards cover the bottom of the page, so without this
    // the owner's "especially in homepage" backdrop would be invisible there.
    Icon(
        com.ramachess.app.ui.theme.RamaIcons.Rook, null, tint = tint.copy(alpha = alpha * 0.85f),
        modifier = Modifier.align(Alignment.TopEnd).offset(x = 30.dp, y = (-20).dp).size(200.dp).rotate(12f),
    )
    Icon(
        com.ramachess.app.ui.theme.RamaIcons.Knight, null, tint = tint.copy(alpha = alpha * 0.9f),
        modifier = Modifier.align(Alignment.BottomStart).offset(x = (-40).dp, y = 40.dp).size(240.dp).rotate(10f),
    )
}


// ─────────────────────────────────────────────────────────────────────────────
// Controls that the sheets and settings pages share (2026-09-05 wave: Rush setup,
// Engine settings, the Analyse "More" / "Options" sheets, Settings).
// ─────────────────────────────────────────────────────────────────────────────

/** A neutral card: the surface plus a hairline rim, nothing else. The same card Profile uses. */
fun Modifier.proCard(shape: Shape, surface: Color): Modifier = this
    // The mockups float every card a little off the page: a soft, low shadow, invisible on the
    // dark theme where the page is nearly black anyway.
    .shadow(3.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.10f), spotColor = Color.Black.copy(alpha = 0.14f))
    .clip(shape)
    .background(surface)
    .proRim(shape, tint = Color.White, top = 0.10f, bottom = 0.03f)

/**
 * A choice chip. Selected = the brand gradient with white text; unselected = outlined on the card
 * surface. [enabled] false greys it out (an option above what the phone can run).
 */
@Composable
fun ProChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    compact: Boolean = false,
) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
    val base = if (selected) modifier.proGradient(RamaGreen, shape).proRim(shape)
    else modifier.clip(shape).background(com.ramachess.app.ui.theme.IosCard).border(1.dp, com.ramachess.app.ui.theme.IosSeparator, shape)
    androidx.compose.foundation.layout.Box(
        base
            .then(if (enabled) Modifier.bounceClick(onClick = onClick) else Modifier.alpha(0.4f))
            .padding(horizontal = if (compact) 12.dp else 10.dp, vertical = if (compact) 8.dp else 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.material3.Text(
            label,
            style = androidx.compose.material3.MaterialTheme.typography.labelLarge.copy(
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                color = if (selected) Color.White else com.ramachess.app.ui.theme.RamaDark,
            ),
            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
    }
}

/** The 40dp rounded icon tile used at the start of a row: a neutral fill and a dark glyph. */
@Composable
fun ProIconTile(icon: ImageVector, tint: Color = com.ramachess.app.ui.theme.RamaDark, bg: Color = com.ramachess.app.ui.theme.IosFill, size: Dp = 40.dp) {
    androidx.compose.foundation.layout.Box(
        Modifier.size(size).clip(androidx.compose.foundation.shape.RoundedCornerShape(11.dp)).background(bg),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.52f)) }
}

/** Uppercase section label above a card, indented to the card's text. */
@Composable
fun ProSectionLabel(text: String, modifier: Modifier = Modifier, hint: String? = null) {
    Row(
        modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 14.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Text(
            text.uppercase(),
            style = androidx.compose.material3.MaterialTheme.typography.labelMedium.copy(
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                color = com.ramachess.app.ui.theme.IosLabelSecondary,
                letterSpacing = androidx.compose.ui.unit.TextUnit(1.2f, androidx.compose.ui.unit.TextUnitType.Sp),
            ),
        )
        // The mockups put a one-line explanation at the right of the label, in the same grey.
        if (hint != null) {
            Spacer(Modifier.weight(1f))
            androidx.compose.material3.Text(
                hint,
                style = androidx.compose.material3.MaterialTheme.typography.labelSmall.copy(color = com.ramachess.app.ui.theme.IosLabelTertiary),
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
    }
}

/** A row in a sheet or settings card: icon tile, title (+ subtitle), value, chevron. */
@Composable
fun ProRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    value: String? = null,
    iconTint: Color = com.ramachess.app.ui.theme.RamaDark,
    chevron: Boolean = true,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val alpha = if (enabled) 1f else 0.5f
    androidx.compose.foundation.layout.Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null && enabled) Modifier.bounceClick(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 11.dp)
            .alpha(alpha),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProIconTile(icon, tint = iconTint)
        Spacer(Modifier.width(14.dp))
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            androidx.compose.material3.Text(
                title,
                style = androidx.compose.material3.MaterialTheme.typography.bodyLarge.copy(color = com.ramachess.app.ui.theme.RamaDark),
            )
            if (subtitle != null) androidx.compose.material3.Text(
                subtitle,
                style = androidx.compose.material3.MaterialTheme.typography.labelMedium.copy(color = com.ramachess.app.ui.theme.IosLabelSecondary),
            )
        }
        if (value != null) {
            Spacer(Modifier.width(8.dp))
            androidx.compose.material3.Text(
                value,
                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium.copy(color = com.ramachess.app.ui.theme.IosLabelSecondary),
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
        if (trailing != null) { Spacer(Modifier.width(8.dp)); trailing() }
        if (chevron) {
            Spacer(Modifier.width(6.dp))
            Icon(
                androidx.compose.material.icons.Icons.Filled.ChevronRight, null,
                tint = com.ramachess.app.ui.theme.IosLabelTertiary, modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** Hairline between two [ProRow]s, inset to the row's text. */
@Composable
fun ProRowDivider(startInset: Dp = 68.dp) {
    androidx.compose.foundation.layout.Box(
        Modifier.fillMaxWidth().padding(start = startInset).height(0.5.dp).background(com.ramachess.app.ui.theme.IosSeparator),
    )
}
