// Look-alike of Android's androidx.compose.ui.res.painterResource(id: Int): takes an id from the
// R look-alike and draws the bundled Compose resource behind it.
package androidx.compose.ui.res

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.painter.Painter
import com.ramachess.app.ResTable

@Composable
fun painterResource(id: Int): Painter {
    val res = ResTable.drawable(id) ?: return ColorPainter(Color.Transparent)
    return org.jetbrains.compose.resources.painterResource(res)
}
