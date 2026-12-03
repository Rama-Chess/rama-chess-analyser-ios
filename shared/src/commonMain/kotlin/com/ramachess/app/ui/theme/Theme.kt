package com.ramachess.app.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.ramachess.app.data.AppSettings
import kotlin.concurrent.Volatile

// ── Brand + fixed colors (identical in light & dark) ──────────────────────────
// Matched to ramachess.com's CSS design tokens (--accent #00a86b / --accent-dark #008556 /
// light green wash #ecfdf5) so the app and website share one brand identity.
val RamaGreen = Color(0xFF00A86B)       // website --accent (brand primary)
val RamaGreenDark = Color(0xFF008556)   // website --accent-dark (pressed)
val RamaGreenLight = Color(0xFFECFDF5)  // website light green wash
val RamaRed = Color(0xFFFF3B30)         // iOS system red (destructive)
val RamaBoardLight = Color(0xFFEEEED2)
val RamaBoardDark = Color(0xFF769656)
val RamaInk = Color(0xFF1C1C1E)   // fixed dark surface (e.g. hero cards) — never flips; pairs with white text

// iOS system accent colors for settings-style row icons (same in both themes).
val AccentGreen = Color(0xFF34C759)      // iOS system green — accent rings, section tags, hints
val AccentGreenDark = Color(0xFF248A3D)  // its darker partner, for the same purpose
val AccentOrange = Color(0xFFFF9500)
val AccentBlue = Color(0xFF007AFF)
val AccentPurple = Color(0xFFAF52DE)
val AccentRed = Color(0xFFFF3B30)
val AccentTeal = Color(0xFF30B0C7)
val AccentIndigo = Color(0xFF5856D6)
val AccentPink = Color(0xFFFF2D55)
val IosBlue = Color(0xFF007AFF)

// Third-party brand marks — these must NOT be themed; they are the providers' own colours.
val BrandGoogleBlue = Color(0xFF4285F4)
val BrandFacebookBlue = Color(0xFF1877F2)

// Premium accent (matches the website's gold). Same in light & dark.
val PremiumGold = Color(0xFFD4AF37)
val PremiumGoldDark = Color(0xFFB8860B)
/**
 * The hint arrow, everywhere a trainer offers one — puzzles, training, openings, gambits, Play vs
 * bots, the AI coach's board. Orange by the owner's rule ("hint arrows should be orange always"),
 * so a hint reads the same on every board. The one exception is the Analyser, whose hint stays
 * green: there it sits among engine lines and a suggestion arrow, and green is that screen's word
 * for "the engine's move".
 */
val ArrowHintOrange = Color(0xE6FF9500)
val PremiumGoldLight = Color(0xFFFBF3D6)
// RamaChess Pro wears silver where Max wears gold (the plans table calls them Silver and Gold).
val PremiumSilver = Color(0xFF9AA3AE)
val PremiumSilverDark = Color(0xFF6B7280)
// RamaChess Lite (owner, 5 Nov): BRONZE name badge (Pro = silver, Max = gold).
val PremiumBronze = Color(0xFFB87333)
val PremiumBronzeDark = Color(0xFF8C5426)
val PremiumBronzeLight = Color(0xFFF7EADF)

/** True when the app is rendering in dark appearance. Provided by [RamaChessTheme]. */
val LocalDarkTheme = staticCompositionLocalOf { false }

// ── Theme-aware semantic colors (the SAME names flip automatically in dark) ────
// Each is a @Composable getter reading [LocalDarkTheme], so every existing `color = RamaDark`,
// `background(IosCard)` etc. across the app becomes dark-mode aware with no per-screen changes.
private fun pick(dark: Boolean, light: Color, darkC: Color) = if (dark) darkC else light

// Green accent for text/icons sitting on THEMED surfaces (cards/dialogs): deep green in light
// mode, bright green in dark — the fixed RamaGreenDark (#248A3D) is too dim on dark cards.
val RamaGreenAccent: Color @Composable get() = pick(LocalDarkTheme.current, Color(0xFF008556), Color(0xFF12C98A))

// Soft green "chip"/highlight fill — the Elo badge, the lobby's own-row, the resume card. The fixed
// RamaGreenLight (#ECFDF5) these used to hardcode does NOT flip, so in dark mode they rendered as
// white boxes on a black page. Pair this with RamaGreenAccent for the label on top.
val RamaGreenTint: Color @Composable get() = pick(LocalDarkTheme.current, Color(0xFFECFDF5), Color(0xFF10352A))

/** Label ON a [RamaGreenTint] fill: deep green on the pale light fill, plain white on the dark one. */
val RamaOnGreenTint: Color @Composable get() = pick(LocalDarkTheme.current, Color(0xFF047857), Color(0xFFFFFFFF))

// Dark surfaces match the website's dark tokens: --bg #0e0e10, --bg-card #1c1c1e, --text #f2f2f5,
// --text-muted #a8a8b0. Light: --text #1c1c1e, --text-muted #6b7280, --border #e5e7eb.
// Page colours follow the chosen Background (owner, oct26): Default / Pink / Royal Night / the player's photo.
val RamaWhite: Color   @Composable get() = AppBackground.page(LocalDarkTheme.current, pick(LocalDarkTheme.current, Color(0xFFF2F2F7), Color(0xFF0E0E10))) // page bg
val RamaSurface: Color @Composable get() = pick(LocalDarkTheme.current, Color(0xFFFFFFFF), Color(0xFF1C1C1E)) // card/sheet
val RamaDark: Color    @Composable get() = pick(LocalDarkTheme.current, Color(0xFF1C1C1E), Color(0xFFF2F2F5)) // primary label
val RamaGray: Color    @Composable get() = pick(LocalDarkTheme.current, Color(0xFF6B7280), Color(0xFFA8A8B0)) // secondary label
val RamaGrayLight: Color @Composable get() = pick(LocalDarkTheme.current, Color(0xFFE5E7EB), Color(0xFF38383A))

// Full-screen brand surfaces (splash, login, onboarding). Per design direction these are now a SOLID
// surface — no green→white wash. "Greenish-white" blends read as cheap; green and white must stay
// separate (iOS style), so both stops are the same clean page colour and the green lives only in the
// logo/accents on top. Still theme-aware so labels stay legible in dark.
val RamaBrandWashTop: Color    @Composable get() = pick(LocalDarkTheme.current, Color(0xFFFFFFFF), Color(0xFF0E0E10))
val RamaBrandWashBottom: Color @Composable get() = pick(LocalDarkTheme.current, Color(0xFFFFFFFF), Color(0xFF0E0E10))

val IosGroupedBg: Color      @Composable get() = AppBackground.page(LocalDarkTheme.current, pick(LocalDarkTheme.current, Color(0xFFF2F2F7), Color(0xFF0E0E10)))
val IosCard: Color           @Composable get() = pick(LocalDarkTheme.current, Color(0xFFFFFFFF), Color(0xFF1C1C1E))
val IosSeparator: Color      @Composable get() = pick(LocalDarkTheme.current, Color(0xFFE5E7EB), Color(0xFF38383A))
// A surface that must sit ON TOP of an [IosCard] and still be seen — the selected pill of a
// segmented control, a nested tile. [IosCard] cannot do this job in dark mode: it is the same
// #1C1C1E as the card underneath, so the raised element disappears and only its label separates it.
val IosCardRaised: Color     @Composable get() = pick(LocalDarkTheme.current, Color(0xFFFFFFFF), Color(0xFF2C2C2E))
val IosLabelSecondary: Color @Composable get() = pick(LocalDarkTheme.current, Color(0xFF6B7280), Color(0xFFA8A8B0))
val IosLabelTertiary: Color  @Composable get() = pick(LocalDarkTheme.current, Color(0xFFC7C7CC), Color(0xFF48484A))
val IosFill: Color           @Composable get() = pick(LocalDarkTheme.current, Color(0x1F767680), Color(0x3D767680))

// NOTE: `surfaceTint = Color.Transparent` on both schemes is deliberate. Material3 otherwise
// blends the PRIMARY colour (our green) into every elevated surface as a tonal overlay, which
// tinted all AlertDialogs/menus light-green and washed out their text. iOS popups are flat white
// (or flat dark) cards with crisp labels, so we disable the tint app-wide.
private val LightColorScheme = lightColorScheme(
    primary = RamaGreen, onPrimary = Color.White,
    primaryContainer = RamaGreenLight, onPrimaryContainer = RamaGreenDark,
    secondary = Color(0xFF1C1C1E), onSecondary = Color.White,
    background = Color(0xFFF2F2F7), onBackground = Color(0xFF1C1C1E),
    error = RamaRed,
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF1C1C1E),
    surfaceVariant = Color(0xFFE5E7EB), onSurfaceVariant = Color(0xFF6B7280),
    surfaceTint = Color.Transparent,
    outline = Color(0xFFE5E7EB),
)

private val DarkColorScheme = darkColorScheme(
    primary = RamaGreen, onPrimary = Color.White,
    primaryContainer = Color(0xFF0E3A20), onPrimaryContainer = Color(0xFF7CFFB0),
    secondary = Color(0xFFF2F2F5), onSecondary = Color(0xFF1C1C1E),
    background = Color(0xFF0E0E10), onBackground = Color(0xFFF2F2F5),
    error = RamaRed,
    surface = Color(0xFF1C1C1E), onSurface = Color(0xFFF2F2F5),
    surfaceVariant = Color(0xFF2C2C2E), onSurfaceVariant = Color(0xFFA8A8B0),
    surfaceTint = Color.Transparent,
    outline = Color(0xFF38383A),
)

// ── iOS "bordered tinted" button style (white card bg + green hairline border + green label) ──
// Used app-wide to match the website's buttons. Pair [iosBtnColors] with [iosBtnBorder] on a Button.
@Composable
fun iosBtnColors(): ButtonColors = ButtonDefaults.buttonColors(
    containerColor = IosCard, contentColor = RamaGreen,
    disabledContainerColor = IosFill, disabledContentColor = IosLabelSecondary
)

@Composable
fun iosBtnBorder(enabled: Boolean = true): BorderStroke =
    BorderStroke(1.5.dp, if (enabled) RamaGreen else IosSeparator)

/** Destructive variant — white bg, red border + red label (Resign / Quit / Log out). */
@Composable
fun iosRedBtnColors(): ButtonColors = ButtonDefaults.buttonColors(
    containerColor = IosCard, contentColor = RamaRed,
    disabledContainerColor = IosFill, disabledContentColor = IosLabelSecondary
)

@Composable
fun iosRedBtnBorder(enabled: Boolean = true): BorderStroke =
    BorderStroke(1.5.dp, if (enabled) RamaRed else IosSeparator)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun RamaChessTheme(content: @Composable () -> Unit) {
    val dark = when (AppSettings.themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()      // "system"
    }
    // The app draws edge-to-edge (enforced on Android 15+), so the status/nav bars sit over our
    // content. Icon contrast must follow the APP theme (not the system's): dark icons on light
    // surfaces, light icons on dark — otherwise the clock/battery vanish in light mode.
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            view.context.findActivity()?.window?.let { window ->
                val insets = WindowCompat.getInsetsController(window, view)
                insets.isAppearanceLightStatusBars = !dark
                insets.isAppearanceLightNavigationBars = !dark
            }
        }
    }
    appIsDark = dark   // read by premiumNameBrush (not a composable)
    // The app uses the phone's OWN text size (Settings > Display > Font size), never a cap (owner nov04: "Default font
    // size of user's font" - the 100% cap of nov03 made his text small). Layouts must fit large fonts themselves.
    CompositionLocalProvider(LocalDarkTheme provides dark) {
        MaterialTheme(
            colorScheme = if (dark) DarkColorScheme else LightColorScheme,
            typography = RamaTypography,
            content = content
        )
    }
}

/**
 * Premium names are drawn in a fine metallic gradient, not one flat colour: gold for Max, silver for
 * Pro. The stops stay mid-tone so the name reads on the light and the dark theme alike.
 */
@Volatile var appIsDark: Boolean = false

// oct22 owner: the light stops melted into white cards ("mixtured with white"). On a light theme the
// metals are darker (steel silver, deep gold); on a dark theme the bright ones stay.
fun premiumNameBrush(tier: String = "max"): androidx.compose.ui.graphics.Brush =
    if (tier == "lite") androidx.compose.ui.graphics.Brush.linearGradient(
        if (appIsDark) listOf(Color(0xFFA8683A), Color(0xFFE0A877), Color(0xFFB87333), Color(0xFFD69A66))
        else listOf(Color(0xFF6E3F1C), Color(0xFF9A5E2F), Color(0xFF7A4622), Color(0xFF8C5426))
    ) else if (tier == "pro") androidx.compose.ui.graphics.Brush.linearGradient(
        if (appIsDark) listOf(Color(0xFF8E97A3), Color(0xFFD7DCE2), Color(0xFF9AA3AE), Color(0xFFC4CAD2))
        else listOf(Color(0xFF3F4752), Color(0xFF6E7887), Color(0xFF4B5563), Color(0xFF7A8494))
    ) else androidx.compose.ui.graphics.Brush.linearGradient(
        if (appIsDark) listOf(Color(0xFFC08A1E), Color(0xFFEBC862), Color(0xFFD29E30), Color(0xFFF2D27A), Color(0xFFB9821C))
        else listOf(Color(0xFF8A5A00), Color(0xFFB07A10), Color(0xFF7C5000), Color(0xFFA8720C), Color(0xFF6E4600))
    )
