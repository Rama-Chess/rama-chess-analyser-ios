package com.ramachess.app.ui.review

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.ramachess.app.engine.MoveQuality
import com.ramachess.app.i18n.t
import jcompat.util.concurrent.ConcurrentHashMap

/*
 * The Rama move-feedback icons (owner nov03: "For the move feedback we need professional icons. I want you to
 * make them."). Our own family, made by tools/grade-icons/build.py into assets/badges/grades/<id>.svg:
 *   rounded hexagon = exceptional (Brilliant gold "!!", Great royal blue "!"),
 *   circle          = sound (Best emerald crown, Excellent green double chevron, Good sage check, Book brown book),
 *   rounded square  = error (Inaccuracy amber "?!", Mistake orange "?", Miss coral crossed target, Blunder red "??").
 * Every review place (board badge, move table, count table, coach bubble, Skills, share card) and the video
 * styles draw them from here.
 */

/** The grade's icon as an asset URI (the board's square badges and the image loader take this). */
fun gradeAsset(q: MoveQuality): String = "file:///android_asset/badges/grades/${q.id}.svg"

/** The grade's icon, [size] square. */
@Composable
fun GradeBadge(q: MoveQuality, size: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val req = remember(q) { ImageRequest.Builder(ctx).data(gradeAsset(q)).build() }
    AsyncImage(model = req, contentDescription = t(q.label), modifier = modifier.size(size))
}

/** The icons as software bitmaps (video frames, share pictures): made once per size through the app's SVG loader. */
object GradeBitmaps {
    private val cache = ConcurrentHashMap<String, Bitmap>()

    /** Loads every grade at [px] (call off the main thread); cached, so a second call is free. */
    // iOS (nov10, owner: "the Move Feedback icon is different from the APK's"): the same SVG icons drawn into bitmaps for the
    // video styles and share cards (this returned nothing, so the videos showed a stand-in mark instead of our icons).
    suspend fun load(context: Context, px: Int = 192): Map<MoveQuality, Bitmap> {
        val out = HashMap<MoveQuality, Bitmap>()
        for (q in MoveQuality.values()) {
            val key = "${q.id}/$px"
            val hit = cache[key]
            if (hit != null && !hit.isRecycled) { out[q] = hit; continue }
            runCatching {
                val svg = com.ramachess.platform.platformReadResource("files/badges/grades/${q.id}.svg") ?: return@runCatching null
                coil.renderSvgBitmap(svg, px, px)
            }.getOrNull()?.let { cache[key] = it; out[q] = it }
        }
        return out
    }

    /** A bitmap loaded before (any size, the largest wins), or null. */
    fun get(q: MoveQuality): Bitmap? =
        cache.entries.filter { it.key.startsWith("${q.id}/") && !it.value.isRecycled }.maxByOrNull { it.value.width }?.value
}
