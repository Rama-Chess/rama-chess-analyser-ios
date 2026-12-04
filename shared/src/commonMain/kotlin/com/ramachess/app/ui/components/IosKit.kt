package com.ramachess.app.ui.components

import com.ramachess.app.ui.theme.RamaGreen
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ramachess.app.ui.theme.*
import com.ramachess.app.i18n.t

/**
 * iOS (Apple Human Interface) building blocks shared across every screen:
 *  - [IosScreen]         large-title screen scaffold (status bar + back + large bold title + content)
 *  - [IosNavBar]         compact centred nav bar for sub-pages
 *  - [IosSection]        grouped inset section (optional header/footer + white rounded card)
 *  - [IosRow]            standard settings-style row (leading icon, title/subtitle, value, chevron)
 *  - [IosIconBadge]      rounded-square tinted icon
 *  - [IosRowDivider]     inset hairline separator
 *
 * Metrics follow iOS: 16dp section inset, 10dp card corner, 44dp min row height, 0.5dp separators
 * inset to the leading text.
 */

/**
 * True when the page is wider than it is tall — a phone on its side, or a foldable opened flat.
 *
 * Height is the scarce thing there, so a page's hero (big title + blurb + stat chips) is exactly
 * the wrong shape: on the Opening Trainer it filled the whole viewport and pushed every opening
 * below the fold. Pages that draw their own hero use this to drop the blurb and keep the title.
 * [IosScreen] applies the same idea to every page that does NOT draw its own.
 */
@Composable
fun isWideScreen(): Boolean =
    LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }

/**
 * A Home header button (owner's picture, oct01): a dark glass pill with a coloured rim, a soft glow in
 * the same colour and a chevron at the end. Dark glass in the dark theme; in the light theme a white
 * chip with the same rim (owner, oct02: "Events and the other buttons are dark in light mode - fix it").
 */
@Composable
fun HeaderPill(rim: Color, onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val shape = RoundedCornerShape(50)
    val small = LocalConfiguration.current.screenWidthDp < 460
    val dark = com.ramachess.app.ui.theme.LocalDarkTheme.current
    Row(
        modifier
            .shadow(if (dark) 5.dp else 3.dp, shape, ambientColor = rim, spotColor = rim)
            .clip(shape)
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(
                if (dark) listOf(
                    androidx.compose.ui.graphics.lerp(Color(0xFF20262B), rim, 0.20f),
                    androidx.compose.ui.graphics.lerp(Color(0xFF0E1215), rim, 0.08f))
                else listOf(Color.White, androidx.compose.ui.graphics.lerp(Color.White, rim, 0.10f))))
            .border(1.2.dp, rim.copy(alpha = if (dark) 0.8f else 0.62f), shape)
            .clickable(onClick = onClick)
            .padding(start = if (small) 7.dp else 10.dp, end = if (small) 2.dp else 5.dp, top = if (small) 5.dp else 6.dp, bottom = if (small) 5.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
        Icon(Icons.Filled.ChevronRight, null, tint = (if (dark) Color.White else Color(0xFF1C1C1E)).copy(alpha = if (dark) 0.55f else 0.45f), modifier = Modifier.size(if (small) 13.dp else 17.dp))
    }
}

/** The label inside a [HeaderPill]. */
@Composable
fun HeaderPillText(text: String, color: Color = Color.White) {
    // The callers name the colours of the DARK pill; on the white chip of the light theme each one
    // becomes its readable twin (white -> ink, pale grey -> grey, bright gold -> deep gold).
    val shown = if (com.ramachess.app.ui.theme.LocalDarkTheme.current) color else when (color) {
        Color.White -> Color(0xFF1C1C1E)
        Color(0xFFD5DAE0) -> Color(0xFF4B5563)
        Color(0xFFFFC42E) -> Color(0xFF8A5F00)
        else -> color
    }
    Text(text, color = shown, fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, softWrap = false,
        fontSize = if (LocalConfiguration.current.screenWidthDp < 390) 11.sp else if (LocalConfiguration.current.screenWidthDp < 460) 12.sp else 13.5.sp)
}

/** Large-title screen: iOS "inset grouped" page. [content] scrolls under a big bold title. */
@Composable
fun IosScreen(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    subtitle: String? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    /**
     * Sits on the SAME line as the big title, hard right — for something that belongs to the title
     * rather than to a toolbar (Home's "N Players online" badge). Unlike [trailing] it costs no
     * extra row, so the page below does not move down when it appears.
     */
    titleTrailing: (@Composable RowScope.() -> Unit)? = null,
    /** Chips at the right end of the SUBTITLE row (Home: the streak flame and the Awards trophy). */
    subtitleTrailing: (@Composable RowScope.() -> Unit)? = null,
    scrollable: Boolean = true,
    /**
     * Space above the large title. Defaults to the standard 2dp; a screen whose action row already
     * provides the breathing space (Home, with its online badge) passes 0 so that adding a trailing
     * control does not push the whole page down by the height of the row.
     */
    titleTopPadding: Dp = 2.dp,
    background: Color = IosGroupedBg,
    /** Paint the title's last word in the brand green: "Rama Chess" reads as a wordmark, not a label. */
    accentLastWord: Boolean = false,
    /** Replaces the whole title area (Home's top bar, oct26). */
    header: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    // Landscape (and a foldable opened flat) is a SHORT, WIDE page, and both halves of that hurt a
    // layout drawn for a tall narrow one: the big title eats a third of the height before any
    // content, and every card stretches to the full width as one long band.
    //
    // So on a wide screen the title shrinks and the page is held to a centred column (1100dp at most,
    // which only a tablet reaches). Portrait is untouched — there the cap is wider than the screen,
    // so it does nothing at all.
    val cfg = LocalConfiguration.current
    val wide = cfg.screenWidthDp > cfg.screenHeightDp
    Box(modifier.fillMaxSize().background(background)) {
    ChessBackdrop()   // the mockups' faint pieces behind every page
    Column(
        Modifier.fillMaxHeight().align(Alignment.TopCenter)
            // Sideways the page takes the whole width of a phone (about 800dp) and up to 1100dp of a
            // tablet, so its cards can stand in 2-3 columns (AdaptiveGrid) instead of one 720dp band.
            // Windows app (owner nov12 "fill every of the screen"): the whole window, a small side margin only.
            .then(if (wide && com.ramachess.platform.isDesktopApp) Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                  else if (wide) Modifier.widthIn(max = 1100.dp).fillMaxWidth() else Modifier.fillMaxWidth())
    ) {
        if (header != null) header() else Column {   // no statusBarsPadding: the app's Scaffold already reserves the status bar (see AiHeader)
            if (onBack != null || trailing != null) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onBack != null) IosBackButton(onBack)
                    Spacer(Modifier.weight(1f))
                    if (trailing != null) Row(verticalAlignment = Alignment.CenterVertically, content = trailing)
                }
            }
            Column(
                Modifier.padding(
                    start = 16.dp, end = 16.dp,
                    top = if (wide) 0.dp else titleTopPadding,
                    bottom = if (wide) 4.dp else 8.dp,
                )
            ) {
                val titleStyle = MaterialTheme.typography.headlineLarge.copy(
                    fontWeight = FontWeight.Bold, color = RamaDark,
                    // Small phones with chips beside the title: a little smaller so it all fits on one line.
                    fontSize = if (wide) 22.sp else if (titleTrailing != null && cfg.screenWidthDp < 390) 22.sp
                        else if (titleTrailing != null && cfg.screenWidthDp < 460) 25.sp else 30.sp,
                )
                val lastSpace = title.lastIndexOf(' ')
                // One line when something sits beside it (Home's chips): "Rama Chess" must never break in two.
                val titleText: @Composable (Modifier, Boolean) -> Unit = { m, oneLine ->
                    if (accentLastWord && lastSpace > 0) {
                        Text(
                            buildAnnotatedString {
                                append(title.substring(0, lastSpace + 1))
                                withStyle(SpanStyle(color = RamaGreen)) { append(title.substring(lastSpace + 1)) }
                            },
                            style = titleStyle, modifier = m, maxLines = if (oneLine) 1 else Int.MAX_VALUE, softWrap = !oneLine,
                        )
                    } else {
                        Text(title, style = titleStyle, modifier = m, maxLines = if (oneLine) 1 else Int.MAX_VALUE, softWrap = !oneLine)
                    }
                }
                val subtitleBlock: @Composable () -> Unit = {
                    if (subtitle != null) {
                        Spacer(Modifier.height(2.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            // Beside buttons on a phone the line is set a little smaller, and ends in "…" rather than mid-word.
                            Text(subtitle, style = MaterialTheme.typography.bodyMedium.copy(color = IosLabelSecondary,
                                fontSize = if (subtitleTrailing != null && cfg.screenWidthDp < 460) 12.sp else MaterialTheme.typography.bodyMedium.fontSize),
                                modifier = Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            if (subtitleTrailing != null) Spacer(Modifier.width(6.dp))
                            if (subtitleTrailing != null) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, content = subtitleTrailing)
                        }
                    }
                }
                if (titleTrailing != null) {
                    // Title and chips share ONE row; the subtitle goes under them at full width.
                    // The TITLE is measured first and takes the width it needs (owner's screenshot, oct01: the
                    // buttons covered "Rama Chess"); the buttons get what is left, pushed to the right.
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        titleText(Modifier, true)
                        Spacer(Modifier.width(6.dp))
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically, content = titleTrailing)
                    }
                    subtitleBlock()
                } else { titleText(Modifier, false); subtitleBlock() }
            }
        }
        val inner = if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier
        Column(Modifier.fillMaxSize().then(inner)) {
            content()
            Spacer(Modifier.height(24.dp + com.ramachess.app.ui.theme.LiquidGlass.barInset))   // iOS port: liquid glass (page runs under the glass tab bar)
        }
    }
    }
}

/** Compact centred nav bar (for sub-pages that aren't large-title screens). */
@Composable
fun IosNavBar(
    title: String,
    onBack: (() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    Box(Modifier.fillMaxWidth().background(IosCard).appTopBarPadding()) {   // Analyser (dec04): no Scaffold reserves the status bar here, so the bar does it (Back sat on the clock)
        Box(Modifier.fillMaxWidth().height(44.dp)) {
            if (onBack != null) Box(Modifier.align(Alignment.CenterStart).padding(start = 8.dp)) { IosBackButton(onBack) }
            // A long title (a game "White vs Black") stays between the back button and the right side
            // and ends in "..." instead of running under them (owner, oct22).
            Text(
                title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, color = RamaDark),
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.align(Alignment.Center).fillMaxWidth()
                    .padding(horizontal = if (onBack != null || trailing != null) 96.dp else 16.dp)
            )
            if (trailing != null) Row(
                Modifier.align(Alignment.CenterEnd).padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically, content = trailing
            )
        }
        IosRowDivider(startInset = 0.dp)
    }
}

@Composable
fun IosBackButton(onBack: () -> Unit, tint: Color = RamaGreen) {
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onBack).padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.AutoMirrored.Filled.ArrowBackIos, t("Back"), tint = tint, modifier = Modifier.size(20.dp))
        Text(t("Back"), style = MaterialTheme.typography.titleMedium.copy(color = tint))
    }
}

/** Grouped inset section: optional uppercase header, white rounded card of rows, optional footer. */
@Composable
fun IosSection(
    modifier: Modifier = Modifier,
    header: String? = null,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        if (header != null) {
            Text(
                header.uppercase(),
                style = MaterialTheme.typography.labelMedium.copy(color = IosLabelSecondary, letterSpacing = 0.6.sp),
                modifier = Modifier.padding(start = 6.dp, top = 14.dp, bottom = 6.dp)
            )
        } else {
            Spacer(Modifier.height(14.dp))
        }
        Column(Modifier.clip(RoundedCornerShape(10.dp)).background(IosCard)) { content() }
        if (footer != null) {
            Text(
                footer,
                style = MaterialTheme.typography.bodySmall.copy(color = IosLabelSecondary),
                modifier = Modifier.padding(start = 6.dp, top = 6.dp, end = 6.dp)
            )
        }
    }
}

/** Standard iOS settings row. Set [divider] = false on the last row of a section. */
@Composable
fun IosRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    iconBg: Color = RamaGreen,
    iconTint: Color = Color.White,
    value: String? = null,
    showChevron: Boolean = true,
    enabled: Boolean = true,
    titleColor: Color = RamaDark,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    divider: Boolean = true
) {
    Column {
        Row(
            modifier
                .fillMaxWidth()
                .then(if (onClick != null && enabled) Modifier.bounceClick(onClick = onClick) else Modifier)
                .heightIn(min = 44.dp)
                .padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                IosIconBadge(leadingIcon, iconBg, iconTint)
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Normal,
                        color = if (enabled) titleColor else IosLabelSecondary
                    )
                )
                if (subtitle != null) Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(color = IosLabelSecondary)
                )
            }
            if (value != null) {
                Spacer(Modifier.width(8.dp))
                Text(value, style = MaterialTheme.typography.bodyLarge.copy(color = IosLabelSecondary))
            }
            trailing?.let { Spacer(Modifier.width(8.dp)); it() }
            if (showChevron) {
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Filled.ChevronRight, null, tint = IosLabelTertiary, modifier = Modifier.size(20.dp))
            }
        }
        if (divider) IosRowDivider(startInset = if (leadingIcon != null) 58.dp else 16.dp)
    }
}

/** Rounded-square tinted icon (iOS settings-style, ~30dp). */
@Composable
fun IosIconBadge(icon: ImageVector, bg: Color = RamaGreen, tint: Color = Color.White, size: Dp = 30.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(7.dp)).background(bg), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.6f))
    }
}

/** Inset hairline separator. */
@Composable
fun IosRowDivider(startInset: Dp = 16.dp) {
    Box(Modifier.fillMaxWidth().height(0.5.dp).padding(start = startInset).background(IosSeparator))
}

/** iOS-style switch colors: green track when on, light-gray track when off, white thumb, no border. */
@Composable
fun iosSwitchColors(): SwitchColors = SwitchDefaults.colors(
    checkedThumbColor = Color.White,
    checkedTrackColor = RamaGreen,
    checkedBorderColor = Color.Transparent,
    uncheckedThumbColor = Color.White,
    uncheckedTrackColor = RamaGrayLight,
    uncheckedBorderColor = Color.Transparent
)
