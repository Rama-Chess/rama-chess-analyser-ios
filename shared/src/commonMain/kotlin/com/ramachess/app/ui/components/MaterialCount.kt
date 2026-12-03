package com.ramachess.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.ramachess.app.data.AppSettings
import com.ramachess.app.ui.theme.PieceSets
import com.ramachess.app.ui.theme.RamaGreenDark
import com.ramachess.app.ui.theme.RamaRed

/**
 * The material count of a standard game (owner, oct02): what each side has captured and who is ahead,
 * shown on the player's own bar, in the row of the name.
 *
 * Read from the position alone, so it is right at any point of a replay too. [whiteTook] / [blackTook]
 * are the piece types each side has captured (lowercase, weakest first); [diff] is White's material
 * minus Black's in pawns (P1 N3 B3 R5 Q9). A promoted pawn counts as what it became.
 */
data class Material(val whiteTook: String, val blackTook: String, val diff: Int) {
    fun tookBy(color: String) = if (color == "w") whiteTook else blackTook
    /** Points [color] is ahead (+) or behind (-). */
    fun leadOf(color: String) = if (color == "w") diff else -diff
}

private val START = mapOf('p' to 8, 'n' to 2, 'b' to 2, 'r' to 2, 'q' to 1)
private val VALUE = mapOf('p' to 1, 'n' to 3, 'b' to 3, 'r' to 5, 'q' to 9)
private const val ORDER = "pnbrq"

fun materialOf(fen: String): Material {
    val white = HashMap<Char, Int>(); val black = HashMap<Char, Int>()
    for (c in fen.substringBefore(' ')) {
        if (!c.isLetter()) continue
        val m = if (c.isUpperCase()) white else black
        m[c.lowercaseChar()] = (m[c.lowercaseChar()] ?: 0) + 1
    }
    // What is missing from a side's starting army is what the other side took.
    fun missing(m: Map<Char, Int>) = buildString { for (t in ORDER) repeat(((START[t] ?: 0) - (m[t] ?: 0)).coerceAtLeast(0)) { append(t) } }
    fun points(m: Map<Char, Int>) = ORDER.sumOf { (m[it] ?: 0) * (VALUE[it] ?: 0) }
    return Material(whiteTook = missing(black), blackTook = missing(white), diff = points(white) - points(black))
}

/**
 * [took] drawn as small pieces of the OTHER side's colour ([takerWhite] = the player on this bar is White).
 * One fixed height, so the row it sits in never grows or moves the board.
 */
@Composable
fun CapturedPieces(took: String, takerWhite: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefix = if (takerWhite) "b" else "w"
    Row(modifier.height(16.dp), verticalAlignment = Alignment.CenterVertically) {
        // Same pieces sit close together, a small gap between kinds (as on chess.com).
        var prev = ' '
        for (t in took) {
            if (prev != ' ' && prev != t) Spacer(Modifier.width(2.dp))
            prev = t
            // An 8 dp slot holding a 14 dp piece: neighbours overlap a little, so fifteen captures still fit.
            Box(Modifier.width(8.dp), contentAlignment = Alignment.Center) {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(PieceSets.assetUri(AppSettings.pieceSetId, prefix + t.uppercaseChar())).build(),
                    contentDescription = null, modifier = Modifier.requiredSize(14.dp),
                )
            }
        }
    }
}

/** "+3" in green for the side ahead, "-3" in red for the side behind, nothing when the material is level. */
@Composable
fun MaterialLead(lead: Int, modifier: Modifier = Modifier) {
    if (lead == 0) return
    Text(if (lead > 0) "+$lead" else "$lead", color = if (lead > 0) RamaGreenDark else RamaRed, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, softWrap = false, modifier = modifier)
}
