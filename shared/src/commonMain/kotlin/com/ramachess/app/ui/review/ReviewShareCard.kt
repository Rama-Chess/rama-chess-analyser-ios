package com.ramachess.app.ui.review

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.widget.Toast
import androidx.core.content.res.ResourcesCompat
import com.ramachess.app.R
import com.ramachess.app.engine.MoveQuality
import com.ramachess.app.engine.review.EloFit
import com.ramachess.app.engine.review.GameReport
import com.ramachess.app.engine.review.ReviewGrader
import com.ramachess.app.engine.review.ReviewPgn
import com.ramachess.app.i18n.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import jcompat.io.File
import jcompat.lang.System
import jcompat.coroutines.IO

/**
 * The Game Review share picture (owner nov03, "Share" page): our own 1080 x 1350 card - both players with their
 * accuracy and game rating, the grade count table with our badges, the opening, Rama Chess brand. Plus the
 * game as PGN and a link that opens it on ramachess.com's analysis board.
 */
object ReviewShareCard {
    const val W = 1080
    const val H = 1350

    /** The grade badges as bitmaps (SVG assets through the app's image loader). */
    suspend fun badges(ctx: Context): Map<MoveQuality, Bitmap> = withContext(Dispatchers.IO) {
        val out = HashMap<MoveQuality, Bitmap>()
        for (q in ReviewGrader.TABLE_ORDER) runCatching {
            val req = coil.request.ImageRequest.Builder(ctx).data(reviewBadge(q)).allowHardware(false).size(96).build()
            val d = coil.Coil.imageLoader(ctx).execute(req).drawable ?: return@runCatching
            val b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
            val c = Canvas(b); d.setBounds(0, 0, 96, 96); d.draw(c)
            out[q] = b
        }
        out
    }

    fun render(ctx: Context, r: GameReport, badges: Map<MoveQuality, Bitmap>): Bitmap {
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val font = { id: Int -> runCatching { ResourcesCompat.getFont(ctx, id) }.getOrNull() ?: Typeface.DEFAULT_BOLD }
        val fBold = font(R.font.poppins_bold); val fExtra = font(R.font.poppins_extrabold); val fMed = font(R.font.poppins_medium)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val wf = W.toFloat(); val hf = H.toFloat()
        val white = 0xFFFFFFFF.toInt(); val soft = 0xB3FFFFFF.toInt(); val green = 0xFF12C98A.toInt()

        // background: deep Rama green
        p.shader = LinearGradient(0f, 0f, wf, hf, intArrayOf(0xFF0C3B2C.toInt(), 0xFF07261D.toInt(), 0xFF041810.toInt()), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, wf, hf, p); p.shader = null

        fun text(s: String, x: Float, y: Float, size: Float, color: Int, tf: Typeface, align: Paint.Align = Paint.Align.LEFT) {
            p.typeface = tf; p.textSize = size; p.color = color; p.textAlign = align; c.drawText(s, x, y, p)
        }
        fun fit(s: String, size: Float, tf: Typeface, max: Float): String {
            p.typeface = tf; p.textSize = size
            if (p.measureText(s) <= max) return s
            var e = s; while (e.length > 1 && p.measureText("$e…") > max) e = e.dropLast(1); return "$e…"
        }

        // title
        text(t("GAME REVIEW"), 70f, 120f, 40f, green, fBold)
        text(fit(r.game.opening ?: t("Rama Chess analysis"), 34f, fMed, wf - 140f), 70f, 172f, 34f, soft, fMed)

        // players
        val colX = listOf(wf * 0.30f, wf * 0.74f)
        listOf(Triple(r.game.white, r.white, true), Triple(r.game.black, r.black, false)).forEachIndexed { i, (name, s, isWhite) ->
            val x = colX[i]
            p.color = if (isWhite) 0xFFF2F2F2.toInt() else 0xFF22262A.toInt()
            c.drawCircle(x, 280f, 62f, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 5f; p.color = green; c.drawCircle(x, 280f, 62f, p); p.style = Paint.Style.FILL
            if (!ReviewPlayers.drawFace(c, name, isWhite, x, 280f, 59f)) {   // the real picture (nov03), else initials
                val ini = name.trim().split(Regex("[\\s_]+")).filter { it.isNotEmpty() }.take(2).joinToString("") { it.take(1).uppercase() }.ifEmpty { "?" }
                text(ini, x, 299f, 52f, if (isWhite) 0xFF1C1C1E.toInt() else white, fExtra, Paint.Align.CENTER)
            }
            text(fit(name, 36f, fBold, 420f), x, 394f, 36f, white, fBold, Paint.Align.CENTER)
            text("${s.accuracy}", x, 500f, 100f, white, fExtra, Paint.Align.CENTER)
            text(t("Accuracy"), x, 542f, 26f, soft, fMed, Paint.Align.CENTER)
            if (s.rating > 0) text(EloFit.text(s), x, 606f, 44f, green, fBold, Paint.Align.CENTER)
        }
        if (r.white.rating > 0) text(t(EloFit.label(r)), wf / 2f, 642f, 24f, soft, fMed, Paint.Align.CENTER)

        // count table (nov03 polish: fits above the brand strip; label | White | badge | Black)
        val top = 684f; val rowH = 48f
        p.color = 0x1FFFFFFF; c.drawRoundRect(RectF(60f, top, wf - 60f, top + rowH * ReviewGrader.TABLE_ORDER.size + 24f), 32f, 32f, p)
        val cW = wf * 0.56f; val cMid = wf * 0.70f; val cB = wf * 0.84f
        ReviewGrader.TABLE_ORDER.forEachIndexed { i, q ->
            val y = top + 12f + rowH * i + 34f
            text(t(q.label), 100f, y, 29f, white, fMed)
            text("${r.white.counts[q] ?: 0}", cW, y, 32f, if ((r.white.counts[q] ?: 0) > 0) qColor(q) else 0x66FFFFFF, fBold, Paint.Align.CENTER)
            badges[q]?.let { b -> c.drawBitmap(b, null, RectF(cMid - 19f, y - 30f, cMid + 19f, y + 8f), p) }
            text("${r.black.counts[q] ?: 0}", cB, y, 32f, if ((r.black.counts[q] ?: 0) > 0) qColor(q) else 0x66FFFFFF, fBold, Paint.Align.CENTER)
        }

        // brand strip
        val by = hf - 70f
        p.color = 0x33000000; c.drawRect(0f, hf - 130f, wf, hf, p)
        text("Rama Chess", 70f, by + 16f, 46f, white, fExtra)
        text("ramachess.com", wf - 70f, by + 14f, 30f, soft, fMed, Paint.Align.RIGHT)
        return bmp
    }

    private fun qColor(q: MoveQuality): Int = when (q) {
        MoveQuality.BRILLIANT -> 0xFFF2B705.toInt()
        MoveQuality.GREAT -> 0xFFE3B341.toInt()
        MoveQuality.BEST, MoveQuality.EXCELLENT, MoveQuality.GOOD -> 0xFF7FD6A6.toInt()
        MoveQuality.BOOK -> 0xFFD9B99B.toInt()
        MoveQuality.INACCURACY -> 0xFFF2B36B.toInt()
        MoveQuality.MISTAKE -> 0xFFF08A4B.toInt()
        MoveQuality.MISSED_WIN -> 0xFFB0B8E8.toInt()
        MoveQuality.BLUNDER -> 0xFFFF6B6B.toInt()
    }

    fun sharePicture(context: Context, bmp: Bitmap, r: GameReport) {
        val ctx = context.applicationContext
        val uri = runCatching {
            val dir = File(ctx.cacheDir, "camera").apply { mkdirs() }
            dir.listFiles()?.filter { it.name.startsWith("share_") && it.lastModified() < System.currentTimeMillis() - 3_600_000L }?.forEach { it.delete() }
            val f = File(dir, "share_review_${System.currentTimeMillis()}.png")
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
        }.getOrNull()
        if (uri == null) { Toast.makeText(ctx, t("Could not make the picture. Please try again."), Toast.LENGTH_SHORT).show(); return }
        val text = t("{0} vs {1} - Game Review on Rama Chess", r.game.white, r.game.black) + "\n" + ReviewPgn.webLink(r.game)
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri); putExtra(Intent.EXTRA_TEXT, text)
            clipData = android.content.ClipData.newRawUri("", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { context.startActivity(Intent.createChooser(i, t("Share")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        Unit
    }

    fun shareLink(context: Context, r: GameReport) {
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, t("{0} vs {1} - analyse it on Rama Chess:", r.game.white, r.game.black) + "\n" + ReviewPgn.webLink(r.game))
        }
        runCatching { context.startActivity(Intent.createChooser(i, t("Share")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
