package com.ramachess.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/**
 * Board color themes ported 1:1 from the website's `theme-loader.js` (THEMES array).
 * Gradient themes (grey, walnut, wood) use their `prevLight`/`prevDark` solid fallbacks —
 * exactly the solid colors the site itself falls back to.
 */
data class BoardTheme(val id: String, val label: String, val light: Color, val dark: Color)

/**
 * The 2D board's marks in the board's own family (owner nov05: "match the board theme, calm, clearly visible"), like
 * the 3D palette: [selected] (and the hint, a touch stronger), [lastMove] (yellow-gold family), [legal] dots / rings
 * (a deep shade of the board's own dark square). Premove and check stay red on every board.
 */
data class BoardMarks(val selected: Color, val hint: Color, val lastMove: Color, val legal: Color)

fun boardMarksFor(theme: BoardTheme): BoardMarks {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(theme.dark.toArgb(), hsv)
    val hue = hsv[0]; val sat = hsv[1]
    val grey = sat < 0.18f
    val green = !grey && hue in 60f..170f
    val blue = !grey && hue in 170f..260f
    val purple = !grey && hue in 260f..340f
    // last move: yellow on green boards (chess.com), warm gold on wood, light gold on blue / purple / grey
    val lastMove = when {
        green -> Color(0xA6F6F06A)
        blue -> Color(0xA6F2CC52)
        purple -> Color(0x99F5D36E)
        grey -> Color(0xA6F2CF4E)
        else -> Color(0xA6F4D35E)     // brown / wood / walnut / red family
    }
    // picked square: green on every board except green ones (amber there, so it is never lost)
    val selected = when {
        green -> Color(0x99E8B33A)
        blue -> Color(0x8C3FAF8C)
        else -> Color(0x8C5AA84E)
    }
    val hint = selected.copy(alpha = (selected.alpha + 0.15f).coerceAtMost(0.85f))
    // legal dots: the board's own dark square, much darker, half see-through
    val d = theme.dark
    val legal = Color(d.red * 0.35f, d.green * 0.35f, d.blue * 0.35f, 0.42f)
    return BoardMarks(selected, hint, lastMove, legal)
}

object BoardThemes {
    val all = listOf(
        BoardTheme("brown", "Brown", Color(0xFFF0D9B5), Color(0xFFB58863)),
        BoardTheme("green", "Green", Color(0xFFEEEED2), Color(0xFF769656)),
        BoardTheme("green-soft", "Green Soft", Color(0xFFE8EFD9), Color(0xFF9FB377)),
        BoardTheme("blue-white", "Blue White", Color(0xFFDEE3E6), Color(0xFF4A6FA5)),
        BoardTheme("blue-soft", "Soft Blue", Color(0xFFD4E6F1), Color(0xFF5B8DB8)),
        BoardTheme("grey", "Dark Grey", Color(0xFFD0D5DA), Color(0xFF7A8088)),
        BoardTheme("purple", "Purple", Color(0xFFC8B4DC), Color(0xFF7D4FA0)),
        BoardTheme("lavender", "Lavender", Color(0xFFE6DFF2), Color(0xFF9F90B0)),
        BoardTheme("pink", "Rose Pink", Color(0xFFF5DDE0), Color(0xFFC97A8A)),
        BoardTheme("olive", "Olive", Color(0xFFE6E6C3), Color(0xFF8A9A5B)),
        BoardTheme("walnut", "Walnut", Color(0xFFE0BC88), Color(0xFFA07848)),
        BoardTheme("black-white", "Black & White", Color(0xFFF5F5F5), Color(0xFF6B6B6B)),
        BoardTheme("wood", "Wood", Color(0xFFF2CC78), Color(0xFFB07838)),
        BoardTheme("icy-sea", "Icy Sea", Color(0xFFE0ECF4), Color(0xFF6C8EBF)),
        BoardTheme("maple", "Maple", Color(0xFFF4E1C1), Color(0xFFC2876A)),
        BoardTheme("mint", "Mint", Color(0xFFE3F0E6), Color(0xFF5FA873)),
        // Additional themes.
        BoardTheme("coral", "Coral", Color(0xFFFBE3DA), Color(0xFFE08A6E)),
        BoardTheme("sky", "Sky", Color(0xFFE6F2FB), Color(0xFF7FB3E0)),
        BoardTheme("slate", "Slate", Color(0xFFDDE2E8), Color(0xFF5C6B7A)),
        BoardTheme("emerald", "Emerald", Color(0xFFDDF2E4), Color(0xFF2E9E6B)),
        BoardTheme("sand", "Sand", Color(0xFFF3EAD3), Color(0xFFCBB07A)),
        BoardTheme("midnight", "Midnight", Color(0xFFC7CBD6), Color(0xFF3B3F5C)),
        BoardTheme("crimson", "Crimson", Color(0xFFF3DADF), Color(0xFFB05262)),
        // Earned by rating only (owner, oct26 - a badge, never sold, not even in Max): see RatingThemes.
        BoardTheme("rated-bronze", "Bronze 1200", Color(0xFFF6E3CC), Color(0xFFB0703C)),
        BoardTheme("rated-silver", "Silver 1500", Color(0xFFF1F3F6), Color(0xFF8E99A8)),
        BoardTheme("rated-gold", "Gold 1800", Color(0xFFFFF3CF), Color(0xFFC9A227)),
    )

    /** Unknown id falls back to Brown (all[0]) — the same default the website uses. */
    fun byId(id: String): BoardTheme = all.firstOrNull { it.id == id } ?: all[0]
}

/** Piece sets from `theme-loader.js` (PIECE_SETS). Wikipedia is PNG, the rest are SVG. */
data class PieceSet(val id: String, val label: String, val ext: String)

object PieceSets {
    // nov14 audit #21: only commercial-safe sets ship (licence check: .webwork/credits-nov13/piece-sets-licences.md).
    // The 8 non-commercial lichess sets (alpha, california, cardinal, fresca, gioco, maestro, staunty, tatiana) were
    // removed here AND their folders deleted from composeResources/files/pieces (iPhone + desktop are paid apps).
    // A saved choice of one of them is moved to Merida in AppSettings.init / VideoOptions.load.
    val all = listOf(
        PieceSet("wikipedia", "Wikipedia", "png"),
        PieceSet("cburnett", "CBurnett", "svg"),
        PieceSet("merida", "Merida", "svg"),
        PieceSet("pirouetti", "Pirouetti", "svg"),
        // Rama Chess own 2D set (nov03, waiting for the owner's OK - NOT the default): Merida shapes
        // (GPL, Armando Hernandez Marroquin) with shine gradients, heavier outline, gold K/Q collar.
        // Built by tools/pieces-rama/build.py; licence note in assets/pieces/rama/LICENSE.txt.
        PieceSet("rama", "Rama", "svg"),
        // Rama Chess ORIGINAL sets (nov03): drawn from geometry by tools/pieces-original/build.py, not derived
        // from any existing set (LICENSE.txt in each folder). Free, not the default.
        PieceSet("rama-classic", "Rama Classic", "svg"),
        PieceSet("rama-modern", "Rama Modern", "svg"),
        PieceSet("rama-royal", "Rama Royal", "svg"),
        PieceSet("rama-bold", "Rama Bold", "svg"),
        // owner nov14: "Use all Free Copyright free, more than 8" - commercial-use sets (MIT / Apache / CC BY / CC0),
        // credited in the menu > Credits & Licences (EngineCreditsScreen, owner dec05). LICENSE.txt in each folder.
        PieceSet("chessnut", "Chessnut", "svg"),
        PieceSet("fantasy", "Fantasy", "svg"),
        PieceSet("spatial", "Spatial", "svg"),
        PieceSet("celtic", "Celtic", "svg"),
        PieceSet("rhosgfx", "RhosGFX", "svg"),
        PieceSet("kiwen-suwi", "Kiwen-suwi", "svg"),
        PieceSet("totoy", "Totoy", "svg"),
        PieceSet("papercut", "Papercut", "svg"),
    )

    /** 2D credits (owner nov14): who made each 2D set and its licence - shown in About. */
    data class Credit(val set: String, val author: String, val license: String, val url: String)
    val credits = listOf(
        Credit("Wikipedia, CBurnett", "Colin M.L. Burnett", "GPL-2.0+ / BSD / GFDL", "https://commons.wikimedia.org/wiki/Category:SVG_chess_pieces"),
        Credit("Merida", "Armando Hernandez Marroquin", "GPL-2.0+", "https://github.com/lichess-org/lila"),
        Credit("Pirouetti", "pirouetti (lichess.org)", "AGPL-3.0+", "https://github.com/lichess-org/lila"),
        Credit("Rama (shapes from Merida)", "Rama Chess, Armando Hernandez Marroquin", "GPL-2.0+", "https://ramachess.com/credits/"),
        Credit("Rama Classic, Modern, Royal, Bold", "Rama Chess (original)", "Rama Chess", "https://ramachess.com/credits/"),
        Credit("Chessnut", "Alexis Luengas", "Apache-2.0", "https://github.com/LexLuengas/chessnut-pieces"),
        Credit("Fantasy, Spatial, Celtic", "Maurizio Monge", "MIT", "https://github.com/maurimo/chess-art"),
        Credit("RhosGFX", "RhosGFX", "CC0 1.0", "https://rhosgfx.itch.io/"),
        Credit("Kiwen-suwi", "neverRare", "CC BY 4.0", "https://github.com/neverRare"),
        Credit("Totoy", "Kosal Sen", "CC BY 4.0", "https://creativecommons.org/licenses/by/4.0/"),
        Credit("Papercut", "Nikolay Anzarov", "CC BY 4.0", "https://nikoichu.itch.io/"),
    )

    /** Sound credits (owner nov15: "give credits anyway for sound") - own section in About. */
    val soundCredits = listOf(
        Credit("Move, capture, castling, check, promotion, draw, win, game start, confirm, notification, gift",
            "Rama Chess, made from Kenney recordings (Impact Sounds, Interface Sounds)", "CC0 1.0", "https://kenney.nl/assets"),
        Credit("Clock low time, lose, wrong move", "Rama Chess (original)", "Rama Chess", "https://ramachess.com/credits/#sounds"),
        Credit("Thanks", "Kenney Vleugels (kenney.nl) for the free sound recordings", "CC0 1.0", "https://kenney.nl/"),
    )

    /** The app's default set. */
    const val DEFAULT_ID = "merida"

    // a removed set (owner dec05: the non-commercial lichess sets left this paid app, as in Rama Chess) -> Merida
    fun byId(id: String): PieceSet = all.firstOrNull { it.id == id } ?: all.firstOrNull { it.id == DEFAULT_ID } ?: all[0]


    /** Asset URI for a piece, e.g. ("wikipedia","wK") -> file:///android_asset/pieces/wikipedia/wK.png */
    fun assetUri(setId: String, pieceCode: String): String {
        val set = byId(setId)
        return "file:///android_asset/pieces/${set.id}/$pieceCode.${set.ext}"
    }
}
