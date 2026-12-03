package com.ramachess.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ramachess.app.ui.theme.*
import com.ramachess.app.i18n.t

/*
 * The app's ONE popup look — the settings and confirmation dialogs, matched to the
 * ChatGPT mockup of 2026-09-05: a 24dp card on the app surface, a header with a tinted
 * icon tile + bold title + round close button, uppercase section captions over grouped
 * boxes of rows, a pill stepper, an iOS switch, and one full-width green pill button.
 * The Premium popup (UpgradeDialog) shares the card and buttons but keeps its gold.
 */

private val CardShape = RoundedCornerShape(24.dp)
private val GroupShape = RoundedCornerShape(16.dp)
private val PillShape = RoundedCornerShape(999.dp)

/**
 * True inside a pop-up that is standing in a SHORT window (a phone held sideways, about 360dp tall).
 * The kit's own pieces read it to tighten their padding so more of the body shows; a caller's content
 * may read it too.
 */
val LocalRamaDialogCompact = compositionLocalOf { false }

/** A window too short for the roomy pop-up: the header, rows and buttons all tighten. */
@Composable
fun isShortWindow(): Boolean = LocalConfiguration.current.screenHeightDp < 480

/**
 * The entrance every pop-up shares: a short fade with a slight scale-in (220 ms, once, no loop).
 * Put it on the card itself, after the outer padding.
 */
@Composable
fun Modifier.ramaPopIn(): Modifier {
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(220, easing = FastOutSlowInEasing)) }
    return this.graphicsLayer {
        val p = enter.value
        alpha = p
        scaleX = 0.94f + 0.06f * p
        scaleY = 0.94f + 0.06f * p
    }
}

/**
 * The pop-up CARD without the header: the house shape, surface, rim and soft shadow, held to
 * [maxWidth] and to the height of the window, with the entrance animation. [RamaDialog] is built on
 * it; a pop-up that needs its own inside (a photo, a crop area, a picker) uses it directly so it
 * still looks like the rest.
 */
@Composable
fun RamaDialogCard(
    modifier: Modifier = Modifier,
    maxWidth: Dp = 420.dp,
    contentPadding: PaddingValues? = null,
    fullScreen: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val cfg = LocalConfiguration.current
    val compact = cfg.screenHeightDp < 480
    val outerV = if (compact) 8.dp else 20.dp
    CompositionLocalProvider(LocalRamaDialogCompact provides compact) {
        // A full-screen page (owner, oct02: the Analyser's engine settings): the whole window, square
        // corners, the same header on top and the button pinned at the bottom, clear of the system bar.
        if (fullScreen) Column(
            modifier
                .fillMaxSize()
                .ramaPopIn()
                .background(IosCard)
                // The window reports no insets: keep the header clear of the status bar and the pinned
                // button clear of the navigation bar / the bottom edge (see SystemInsets.kt).
                .chatHeaderInsets()
                .dialogBottomInsets()
                .padding(
                    contentPadding ?: if (compact) PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 10.dp)
                    else PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 16.dp)
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) { Column(Modifier.widthIn(max = 720.dp).fillMaxSize(), content = content) }
        else Column(
            modifier
                .padding(horizontal = 18.dp, vertical = outerV)
                .widthIn(max = maxWidth)
                .fillMaxWidth()
                // Bound to the window: the header and the buttons keep their height, the body scrolls.
                .heightIn(max = (cfg.screenHeightDp - (if (compact) 16 else 88)).coerceAtLeast(220).dp)
                .ramaPopIn()
                .shadow(if (compact) 8.dp else 16.dp, CardShape, clip = false, ambientColor = Color.Black.copy(alpha = 0.18f), spotColor = Color.Black.copy(alpha = 0.22f))
                .clip(CardShape)
                .background(IosCard)
                .border(1.dp, IosSeparator.copy(alpha = 0.6f), CardShape)
                .padding(
                    contentPadding ?: if (compact) PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 12.dp)
                    else PaddingValues(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 16.dp)
                ),
            content = content,
        )
    }
}

/**
 * The popup card. [primary] is the full-width green button at the bottom (the usual "Done");
 * [secondary] a quiet text button under it; [destructive] paints the primary red.
 *
 * The card is centred, at most [maxWidth] wide (so it does not stretch across a sideways tablet) and
 * never taller than the window: the header and the buttons always stay on screen and only the body
 * scrolls. In a wide-and-short window (a phone held sideways) the two buttons sit side by side.
 * [dismissible] false = the back key and a tap outside do nothing (a gate the user must answer).
 */
@Composable
fun RamaDialog(
    title: String,
    onDismiss: () -> Unit,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    primary: Pair<String, () -> Unit>? = null,
    secondary: Pair<String, () -> Unit>? = null,
    destructive: Boolean = false,
    primaryEnabled: Boolean = true,
    showClose: Boolean = true,
    maxWidth: Dp = 420.dp,
    dismissible: Boolean = true,
    gold: Boolean = false,
    fullScreen: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val cfg = LocalConfiguration.current
    val compact = cfg.screenHeightDp < 480
    val sideBySide = compact && cfg.screenWidthDp > cfg.screenHeightDp
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = dismissible, dismissOnClickOutside = dismissible),
    ) {
        // Sideways on a phone the card may be a little wider: it is the height that is scarce there,
        // and two buttons side by side need the room for their labels.
        RamaDialogCard(maxWidth = if (sideBySide && maxWidth < 520.dp) 520.dp else maxWidth, fullScreen = fullScreen) {
            RamaDialogHeader(title = title, subtitle = subtitle, icon = icon, iconTint = iconTint ?: if (gold) PremiumGold else null, onClose = if (showClose) onDismiss else null)
            Spacer(Modifier.height(if (compact) 8.dp else 12.dp))
            val scroll = rememberScrollState()
            // A hairline appears above / below the body only while there is more to scroll to.
            Box(Modifier.fillMaxWidth().height(0.5.dp).background(if (scroll.canScrollBackward) IosSeparator else Color.Transparent))
            Column(Modifier.weight(1f, fill = fullScreen).verticalScroll(scroll)) {
                Spacer(Modifier.height(2.dp))
                content()
                Spacer(Modifier.height(2.dp))
            }
            Box(Modifier.fillMaxWidth().height(0.5.dp).background(if (scroll.canScrollForward) IosSeparator else Color.Transparent))
            if (primary != null || secondary != null) {
                Spacer(Modifier.height(if (compact) 10.dp else 14.dp))
                if (sideBySide && primary != null && secondary != null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        RamaDialogQuietButton(t(secondary.first), secondary.second, Modifier.weight(1f))
                        RamaDialogButton(t(primary.first), onClick = primary.second, destructive = destructive, enabled = primaryEnabled, gold = gold, modifier = Modifier.weight(1f))
                    }
                } else {
                    if (primary != null) RamaDialogButton(t(primary.first), onClick = primary.second, destructive = destructive, enabled = primaryEnabled, gold = gold)
                    if (secondary != null) {
                        Spacer(Modifier.height(if (primary != null) 4.dp else 0.dp))
                        RamaDialogQuietButton(t(secondary.first), secondary.second, Modifier.fillMaxWidth(), filled = false)
                    }
                }
            }
        }
    }
}

/** The pop-up header: a tinted icon tile, the bold title over a quiet subtitle, a round close button. */
@Composable
fun RamaDialogHeader(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    onClose: (() -> Unit)? = null,
) {
    val compact = LocalRamaDialogCompact.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            val tile = if (compact) 36.dp else 44.dp
            val tint = iconTint ?: RamaGreen
            Box(
                Modifier.size(tile).clip(RoundedCornerShape(if (compact) 11.dp else 14.dp)).background(tint)
                    .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(if (compact) 11.dp else 14.dp)),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, tint = if (tint == PremiumGold) RamaInk else Color.White, modifier = Modifier.size(if (compact) 20.dp else 24.dp)) }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold, color = RamaDark,
                    fontSize = if (compact) 17.sp else 19.sp, lineHeight = if (compact) 21.sp else 24.sp, letterSpacing = (-0.2).sp,
                ),
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(color = IosLabelSecondary, fontSize = 13.sp, lineHeight = 17.sp),
                    maxLines = if (compact) 3 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onClose != null) {
            Spacer(Modifier.width(8.dp))
            // A 44dp touch target around a 30dp round button.
            Box(Modifier.size(if (compact) 40.dp else 44.dp).clip(CircleShape).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                Box(Modifier.size(30.dp).clip(CircleShape).background(IosFill), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Close, t("Close"), tint = IosLabelSecondary, modifier = Modifier.size(17.dp))
                }
            }
        }
    }
}

/** The full-width pill button every popup ends with. */
@Composable
fun RamaDialogButton(
    label: String, onClick: () -> Unit, destructive: Boolean = false, enabled: Boolean = true, gold: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val bg = when { gold -> PremiumGold; destructive -> RamaRed; else -> RamaGreen }
    val compact = LocalRamaDialogCompact.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && enabled) 0.975f else 1f, label = "dialogButton")
    Button(
        onClick = onClick, enabled = enabled,
        modifier = modifier.fillMaxWidth().heightIn(min = if (compact) 44.dp else 50.dp).graphicsLayer { scaleX = scale; scaleY = scale },
        shape = PillShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = bg, contentColor = if (gold) RamaInk else Color.White,
            disabledContainerColor = IosFill, disabledContentColor = IosLabelSecondary,
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
        interactionSource = interaction,
    ) { Text(label, fontWeight = FontWeight.Bold, fontSize = 15.5.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center) }
}

/**
 * The quiet partner of [RamaDialogButton] ("Cancel", "Not now"): a grey pill when [filled] (beside the
 * primary in a sideways window), plain text otherwise (under it).
 */
@Composable
fun RamaDialogQuietButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, filled: Boolean = true) {
    val compact = LocalRamaDialogCompact.current
    Box(
        modifier
            .heightIn(min = if (compact) 44.dp else if (filled) 50.dp else 44.dp)
            .clip(PillShape)
            .then(if (filled) Modifier.background(IosFill) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, color = if (filled) RamaDark else IosLabelSecondary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
            lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        )
    }
}

/** The tiny uppercase caption over a group of rows. */
@Composable
fun RamaDialogSection(title: String) {
    Text(
        title.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(color = IosLabelSecondary, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp, fontSize = 11.sp),
        modifier = Modifier.padding(start = 6.dp, top = if (LocalRamaDialogCompact.current) 4.dp else 8.dp, bottom = 6.dp),
    )
}

/** The rounded box that holds rows; put a divider between rows with [RamaDialogDivider]. */
@Composable
fun RamaDialogGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(GroupShape).background(IosGroupedBg).border(1.dp, IosSeparator.copy(alpha = 0.5f), GroupShape),
        content = content,
    )
}

@Composable
fun RamaDialogDivider() {
    HorizontalDivider(color = IosSeparator, thickness = 0.5.dp, modifier = Modifier.padding(start = 52.dp))
}

/**
 * One row: a small tinted icon, a label with an optional subtitle, and either a control on the
 * right ([trailing]) or a chevron when the row itself is the action ([onClick]).
 */
@Composable
fun RamaDialogRow(
    icon: ImageVector,
    label: String,
    subtitle: String? = null,
    enabled: Boolean = true,
    tint: Color? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val alpha = if (enabled) 1f else 0.45f
    val compact = LocalRamaDialogCompact.current
    val accent = tint ?: RamaGreenAccent
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null && enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = if (compact) 44.dp else 48.dp)
            .padding(start = 10.dp, end = 10.dp, top = if (compact) 7.dp else 9.dp, bottom = if (compact) 7.dp else 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The row's icon sits on a soft tile of its own colour, like every other row in the app.
        Box(
            Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(accent.copy(alpha = 0.14f * alpha)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = accent.copy(alpha = alpha), modifier = Modifier.size(18.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, color = RamaDark.copy(alpha = alpha), fontSize = 15.sp, lineHeight = 20.sp))
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.labelSmall.copy(color = IosLabelSecondary.copy(alpha = alpha), fontSize = 12.sp, lineHeight = 15.sp))
        }
        Spacer(Modifier.width(8.dp))
        when {
            trailing != null -> trailing()
            onClick != null -> Icon(Icons.Filled.ChevronRight, null, tint = IosLabelTertiary, modifier = Modifier.size(20.dp))
        }
    }
}

/** A helper line under a row, inside the group. */
@Composable
fun RamaDialogNote(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall.copy(color = IosLabelSecondary, fontSize = 12.sp, lineHeight = 16.sp),
        modifier = Modifier.padding(start = 52.dp, end = 12.dp, bottom = 11.dp),
    )
}

/** The pill stepper: a round minus, the bold value, a round plus. */
@Composable
fun RamaStepper(value: Int, min: Int, max: Int, onChange: (Int) -> Unit, label: (Int) -> String = { "$it" }) {
    Row(
        Modifier.clip(PillShape).background(IosCard).border(1.dp, IosSeparator, PillShape).padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StepperKnob(Icons.Filled.Remove, t("Less"), enabled = value > min) { onChange(value - 1) }
        Text(
            label(value),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = RamaDark, fontSize = 15.sp),
            modifier = Modifier.widthIn(min = 38.dp).padding(horizontal = 4.dp), textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        StepperKnob(Icons.Filled.Add, t("More"), enabled = value < max) { onChange(value + 1) }
    }
}

@Composable
private fun StepperKnob(icon: ImageVector, desc: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp).clip(CircleShape)
            .background(IosFill)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, desc, tint = if (enabled) RamaDark else IosLabelTertiary, modifier = Modifier.size(18.dp)) }
}

/**
 * A yes/no popup in the same look: an icon tile, a bold title, one paragraph, the action as a
 * full-width button (red when [destructive]) and a quiet "Cancel" under it.
 */
@Composable
fun RamaConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    icon: ImageVector? = null,
    destructive: Boolean = false,
    cancelLabel: String = t("Cancel"),
) {
    RamaDialog(
        title = title, onDismiss = onDismiss, icon = icon,
        iconTint = if (destructive) RamaRed else null,
        primary = confirmLabel to { onConfirm() },
        secondary = cancelLabel to onDismiss,
        destructive = destructive, showClose = false,
    ) {
        Text(message, style = MaterialTheme.typography.bodyMedium.copy(color = IosLabelSecondary, fontSize = 14.5.sp, lineHeight = 21.sp))
    }
}
