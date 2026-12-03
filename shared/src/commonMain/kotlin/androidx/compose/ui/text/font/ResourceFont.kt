// Look-alike of Android's Font(resId, weight, style): builds the font from the bundled .ttf
// behind an R.font id. Not @Composable, so the app's top-level `FontFamily(Font(R.font.x, ...))`
// keeps working.
package androidx.compose.ui.text.font

import com.ramachess.app.ResTable
import com.ramachess.platform.platformFont
import com.ramachess.platform.platformReadResource

fun Font(
    resId: Int,
    weight: FontWeight = FontWeight.Normal,
    style: FontStyle = FontStyle.Normal,
): Font {
    val path = ResTable.fontPath(resId) ?: error("Unknown R.font id $resId")
    val bytes = platformReadResource(path) ?: error("Font file missing from the bundle: $path")
    return platformFont(path, bytes, weight, style)
}
